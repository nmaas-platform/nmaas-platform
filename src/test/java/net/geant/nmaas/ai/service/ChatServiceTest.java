package net.geant.nmaas.ai.service;

import net.geant.nmaas.ai.mcp.DecryptedMcpServer;
import net.geant.nmaas.ai.mcp.UserMcpClientRegistry;
import net.geant.nmaas.ai.model.ChatReply;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.tool.ToolCallback;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatServiceTest {

    private final UserChatClientFactory chatClientFactory = mock(UserChatClientFactory.class);
    private final UserMcpServerService mcpServerService = mock(UserMcpServerService.class);
    private final UserMcpClientRegistry mcpClientRegistry = mock(UserMcpClientRegistry.class);

    private final ChatClient chatClient = mock(ChatClient.class);
    private final ChatClient.ChatClientRequestSpec promptSpec = mock(ChatClient.ChatClientRequestSpec.class);
    private final ChatClient.CallResponseSpec callSpec = mock(ChatClient.CallResponseSpec.class);
    private final ChatResponse chatResponse = mock(ChatResponse.class);

    private ChatService underTest;

    @BeforeEach
    void setup() {
        underTest = new ChatService(chatClientFactory, mcpServerService, mcpClientRegistry);

        when(chatClientFactory.getChatClient("testuser")).thenReturn(chatClient);
        when(chatClient.prompt()).thenReturn(promptSpec);
        when(promptSpec.messages(anyList())).thenReturn(promptSpec);
        when(promptSpec.user(anyString())).thenReturn(promptSpec);
        when(promptSpec.tools(any(Object[].class))).thenReturn(promptSpec);
        when(promptSpec.call()).thenReturn(callSpec);
        when(callSpec.chatResponse()).thenReturn(chatResponse);

        ChatResponseMetadata metadata = mock(ChatResponseMetadata.class);
        Usage usage = mock(Usage.class);
        when(chatResponse.getMetadata()).thenReturn(metadata);
        when(metadata.getUsage()).thenReturn(usage);
        when(usage.getPromptTokens()).thenReturn(10);
        when(usage.getCompletionTokens()).thenReturn(32);
        when(usage.getTotalTokens()).thenReturn(42);
        Generation generation = mock(Generation.class);
        AssistantMessage assistantMessage = mock(AssistantMessage.class);
        when(chatResponse.getResult()).thenReturn(generation);
        when(generation.getOutput()).thenReturn(assistantMessage);
        when(assistantMessage.getText()).thenReturn("hello back");
    }

    @Test
    void replyShouldAttachUserMcpTools() {
        when(mcpServerService.enabledServersFor("testuser"))
                .thenReturn(List.of(new DecryptedMcpServer(1L, 1L, "srv", "http://localhost/mcp", null, false)));
        ToolCallback tool = mock(ToolCallback.class);
        when(mcpClientRegistry.toolCallbacksFor(any())).thenReturn(new ToolCallback[]{tool});

        ChatReply reply = underTest.reply("testuser", "hello", List.<Message>of(new UserMessage("earlier")));

        assertEquals("hello back", reply.text());
        assertEquals(42, reply.totalTokens());
        verify(promptSpec).tools(any(Object[].class));
    }

    @Test
    void replyShouldSkipToolsWhenNoneAvailable() {
        when(mcpServerService.enabledServersFor("testuser")).thenReturn(List.of());
        when(mcpClientRegistry.toolCallbacksFor(any())).thenReturn(new ToolCallback[0]);

        ChatReply reply = underTest.reply("testuser", "hello", List.of());

        assertEquals("hello back", reply.text());
        verify(promptSpec, never()).tools(any(Object[].class));
    }

    @Test
    void replyShouldSurviveMcpRegistryFailures() {
        when(mcpServerService.enabledServersFor("testuser"))
                .thenThrow(new IllegalStateException("boom"));

        ChatReply reply = underTest.reply("testuser", "hello", List.of());

        assertEquals("hello back", reply.text());
        verify(promptSpec, never()).tools(any(Object[].class));
    }
}
