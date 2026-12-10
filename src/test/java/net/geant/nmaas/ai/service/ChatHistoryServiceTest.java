package net.geant.nmaas.ai.service;

import net.geant.nmaas.ai.model.ChatMessage;
import net.geant.nmaas.ai.model.ChatRole;
import net.geant.nmaas.ai.repository.ChatMessageRepository;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ChatHistoryServiceTest {

    private final ChatMessageRepository repository = mock(ChatMessageRepository.class);
    private final UserService userService = mock(UserService.class);

    private ChatHistoryService underTest;

    private final User user = new User("testuser");

    @BeforeEach
    void setup() {
        user.setId(42L);
        when(userService.findByUsername("testuser")).thenReturn(Optional.of(user));
        underTest = new ChatHistoryService(repository, userService);
    }

    private ChatMessage message(long id, ChatRole role, String content) {
        ChatMessage msg = new ChatMessage(user, role, content, LocalDateTime.now().withNano(0).plusSeconds(id));
        msg.setId(id);
        return msg;
    }

    @Test
    void shouldReturnHistoryInStoredOrder() {
        when(repository.findByUserIdOrderByIdAsc(42L)).thenReturn(List.of(
                message(1, ChatRole.USER, "hi"),
                message(2, ChatRole.ASSISTANT, "hello")));

        List<ChatMessage> history = underTest.getHistory("testuser");

        assertEquals(2, history.size());
        assertEquals(ChatRole.USER, history.get(0).getRole());
        assertEquals("hi", history.get(0).getContent());
        assertEquals(ChatRole.ASSISTANT, history.get(1).getRole());
    }

    @Test
    void shouldMapRecentMessagesToSpringAiMessages() {
        when(repository.findByUserIdOrderByIdAsc(42L)).thenReturn(List.of(
                message(1, ChatRole.USER, "question"),
                message(2, ChatRole.ASSISTANT, "answer")));

        List<Message> context = underTest.getConversationContext("testuser");

        assertEquals(2, context.size());
        assertInstanceOf(UserMessage.class, context.get(0));
        assertEquals("question", context.get(0).getText());
        assertInstanceOf(AssistantMessage.class, context.get(1));
        assertEquals("answer", context.get(1).getText());
    }

    @Test
    void shouldLimitConversationContextToLastTwentyMessages() {
        List<ChatMessage> history = LongStream.rangeClosed(1, 30)
                .mapToObj(id -> message(id, id % 2 == 1 ? ChatRole.USER : ChatRole.ASSISTANT, "m" + id))
                .toList();
        when(repository.findByUserIdOrderByIdAsc(42L)).thenReturn(history);

        List<Message> context = underTest.getConversationContext("testuser");

        assertEquals(20, context.size());
        assertEquals("m11", context.get(0).getText());
        assertEquals("m30", context.get(19).getText());
    }

    @Test
    void shouldSaveUserMessageWithRoleAndTimestamp() {
        when(repository.countByUserId(42L)).thenReturn(1L);

        underTest.saveUserMessage("testuser", "hello");

        ArgumentCaptor<ChatMessage> captor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(repository).save(captor.capture());
        assertEquals(ChatRole.USER, captor.getValue().getRole());
        assertEquals("hello", captor.getValue().getContent());
        assertEquals(42L, captor.getValue().getUser().getId());
    }

    @Test
    void shouldSaveAssistantMessage() {
        when(repository.countByUserId(42L)).thenReturn(1L);

        underTest.saveAssistantMessage("testuser", "hi there");

        ArgumentCaptor<ChatMessage> captor = ArgumentCaptor.forClass(ChatMessage.class);
        verify(repository).save(captor.capture());
        assertEquals(ChatRole.ASSISTANT, captor.getValue().getRole());
        assertEquals("hi there", captor.getValue().getContent());
    }

    @Test
    void shouldNotPruneWhenAtOrBelowLimit() {
        when(repository.countByUserId(42L)).thenReturn(500L);

        underTest.saveUserMessage("testuser", "hello");

        verify(repository, never()).deleteByUserIdAndIdNotIn(any(), anyCollection());
    }

    @Test
    void shouldPruneHistoryToNewestFiveHundredMessages() {
        when(repository.countByUserId(42L)).thenReturn(501L);
        List<ChatMessage> newest = LongStream.rangeClosed(2, 501)
                .mapToObj(id -> message(id, ChatRole.USER, "m" + id))
                .toList();
        when(repository.findByUserIdOrderByIdDesc(eq(42L), any(Pageable.class))).thenReturn(newest);

        underTest.saveUserMessage("testuser", "hello");

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findByUserIdOrderByIdDesc(eq(42L), pageableCaptor.capture());
        assertEquals(500, pageableCaptor.getValue().getPageSize());

        ArgumentCaptor<List<Long>> idsCaptor = ArgumentCaptor.forClass(List.class);
        verify(repository).deleteByUserIdAndIdNotIn(eq(42L), idsCaptor.capture());
        assertEquals(500, idsCaptor.getValue().size());
        assertTrue(idsCaptor.getValue().contains(2L));
        assertTrue(idsCaptor.getValue().contains(501L));
    }

    @Test
    void shouldClearHistory() {
        underTest.clearHistory("testuser");

        verify(repository).deleteByUserId(42L);
    }

}
