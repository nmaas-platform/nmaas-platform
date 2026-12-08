package net.geant.nmaas.ai.controller;

import net.geant.nmaas.ai.exception.TokenLimitExceeded;
import net.geant.nmaas.ai.model.ChatMessage;
import net.geant.nmaas.ai.model.ChatReply;
import net.geant.nmaas.ai.model.ChatRole;
import net.geant.nmaas.ai.service.ChatFeatureService;
import net.geant.nmaas.ai.service.ChatHistoryService;
import net.geant.nmaas.ai.service.ChatService;
import net.geant.nmaas.ai.service.TokenLimitService;
import net.geant.nmaas.ai.service.UserLlmConfigService;
import net.geant.nmaas.ai.service.UserMcpServerService;
import net.geant.nmaas.portal.persistence.entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatControllerTest {

    private final ChatService chatService = mock(ChatService.class);
    private final TokenLimitService tokenLimitService = mock(TokenLimitService.class);
    private final UserLlmConfigService userLlmConfigService = mock(UserLlmConfigService.class);
    private final ChatFeatureService chatFeatureService = mock(ChatFeatureService.class);
    private final ChatHistoryService chatHistoryService = mock(ChatHistoryService.class);
    private final UserMcpServerService userMcpServerService = mock(UserMcpServerService.class);

    private final ChatController underTest = new ChatController(
            chatService, tokenLimitService, userLlmConfigService, chatFeatureService, chatHistoryService, userMcpServerService);

    @BeforeEach
    void setup() {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken("testuser", null));
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldPersistConversationAroundModelCall() throws TokenLimitExceeded {
        when(userLlmConfigService.hasEnabledConfig("testuser")).thenReturn(false);
        when(chatHistoryService.getConversationContext("testuser")).thenReturn(List.<Message>of(new UserMessage("earlier")));
        when(chatService.reply(org.mockito.ArgumentMatchers.eq("testuser"),
                org.mockito.ArgumentMatchers.eq("hello"),
                org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(new ChatReply("hi there", 42));
        when(tokenLimitService.recordUsage("testuser", 42)).thenReturn(100L);

        ChatController.ChatResponse response = underTest.chat(new ChatController.ChatRequest("hello"));

        assertEquals("hi there", response.reply());
        assertEquals(100, response.dailyTotal());
        assertEquals(TokenLimitService.getDailyLimit(), response.dailyLimit());

        InOrder inOrder = inOrder(chatHistoryService, chatService);
        inOrder.verify(chatHistoryService).getConversationContext("testuser");
        inOrder.verify(chatHistoryService).saveUserMessage("testuser", "hello");
        inOrder.verify(chatService).reply(org.mockito.ArgumentMatchers.eq("testuser"),
                org.mockito.ArgumentMatchers.eq("hello"),
                org.mockito.ArgumentMatchers.anyList());
        inOrder.verify(chatHistoryService).saveAssistantMessage("testuser", "hi there");
        verify(tokenLimitService).checkLimit("testuser");
        verify(tokenLimitService).recordUsage("testuser", 42);
    }

    @Test
    void shouldSkipDailyLimitCheckForUsersWithOwnModel() throws TokenLimitExceeded {
        when(userLlmConfigService.hasEnabledConfig("testuser")).thenReturn(true);
        when(chatHistoryService.getConversationContext("testuser")).thenReturn(List.of());
        when(chatService.reply(org.mockito.ArgumentMatchers.eq("testuser"),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(new ChatReply("ok", 5));
        when(tokenLimitService.recordUsage("testuser", 5)).thenReturn(5L);

        underTest.chat(new ChatController.ChatRequest("question"));

        verify(tokenLimitService, never()).checkLimit("testuser");
        verify(tokenLimitService).recordUsage("testuser", 5);
    }

    @Test
    void shouldReturnMappedHistory() {
        User user = new User("testuser");
        when(chatHistoryService.getHistory("testuser")).thenReturn(List.of(
                new ChatMessage(user, ChatRole.USER, "hi", LocalDateTime.of(2026, 12, 7, 10, 0)),
                new ChatMessage(user, ChatRole.ASSISTANT, "hello", LocalDateTime.of(2026, 12, 7, 10, 0, 5))));

        ChatController.HistoryResponse response = underTest.history();

        assertNotNull(response);
        assertEquals(2, response.messages().size());
        assertEquals("USER", response.messages().get(0).role());
        assertEquals("hi", response.messages().get(0).content());
        assertEquals("ASSISTANT", response.messages().get(1).role());
        assertEquals(LocalDateTime.of(2026, 12, 7, 10, 0, 5), response.messages().get(1).createdAt());
    }

    @Test
    void shouldClearHistory() {
        ResponseEntity<Void> response = underTest.clearHistory();

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(chatHistoryService).clearHistory("testuser");
    }

    @Test
    void shouldCheckMcpServersLimitBeforeChat() throws TokenLimitExceeded {
        when(userLlmConfigService.hasEnabledConfig("testuser")).thenReturn(true);
        when(chatHistoryService.getConversationContext("testuser")).thenReturn(List.of());
        when(chatService.reply(org.mockito.ArgumentMatchers.eq("testuser"),
                org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(new ChatReply("ok", 5));
        when(tokenLimitService.recordUsage("testuser", 5)).thenReturn(5L);

        underTest.chat(new ChatController.ChatRequest("question"));

        verify(userMcpServerService).assertEnabledWithinLimit("testuser");
    }

    @Test
    void shouldReturnConflictWhenMcpServersLimitExceeded() {
        org.mockito.Mockito.doThrow(new net.geant.nmaas.ai.exception.McpServersLimitExceededException("too many"))
                .when(userMcpServerService).assertEnabledWithinLimit("testuser");

        ResponseEntity<ChatController.ErrorResponse> response =
                underTest.handleMcpServersLimit(new net.geant.nmaas.ai.exception.McpServersLimitExceededException(
                        "Too many enabled MCP servers: 6 active, the current limit is 5."));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        assertEquals("Too many enabled MCP servers: 6 active, the current limit is 5.", response.getBody().message());
    }

}
