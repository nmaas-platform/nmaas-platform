package net.geant.nmaas.ai.service;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.ai.model.ChatMessage;
import net.geant.nmaas.ai.model.ChatRole;
import net.geant.nmaas.ai.repository.ChatMessageRepository;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.service.UserService;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Persists the per-user chat conversation history (a single thread per user)
 * and provides the recent messages as conversation context for the model.
 */
@Service
@Slf4j
public class ChatHistoryService {

    /**
     * Maximum number of messages stored per user; older messages are pruned.
     */
    private static final int MAX_STORED_MESSAGES = 500;

    /**
     * Number of recent messages passed to the model as conversation context.
     */
    private static final int CONTEXT_MESSAGES = 20;

    private final ChatMessageRepository repository;
    private final UserService userService;

    public ChatHistoryService(ChatMessageRepository repository, UserService userService) {
        this.repository = repository;
        this.userService = userService;
    }

    public List<ChatMessage> getHistory(String username) {
        return repository.findByUserIdOrderByIdAsc(user(username).getId());
    }

    /**
     * The most recent messages of the conversation, mapped to Spring AI
     * messages. Must be called before the new user message is persisted,
     * so that the new message is not duplicated in the prompt.
     */
    public List<Message> getConversationContext(String username) {
        List<ChatMessage> history = repository.findByUserIdOrderByIdAsc(user(username).getId());
        return history.stream()
                .skip(Math.max(0, history.size() - CONTEXT_MESSAGES))
                .map(ChatHistoryService::toSpringAiMessage)
                .toList();
    }

    @Transactional
    public void saveUserMessage(String username, String content) {
        save(username, ChatRole.USER, content);
    }

    @Transactional
    public void saveAssistantMessage(String username, String content) {
        save(username, ChatRole.ASSISTANT, content);
    }

    @Transactional
    public void clearHistory(String username) {
        User user = user(username);
        repository.deleteByUserId(user.getId());
        log.info("Chat history cleared for user {}", username);
    }

    private void save(String username, ChatRole role, String content) {
        User user = user(username);
        repository.save(new ChatMessage(user, role, content, LocalDateTime.now()));
        prune(username, user);
    }

    /**
     * Keeps only the newest {@link #MAX_STORED_MESSAGES} messages of the user.
     */
    private void prune(String username, User user) {
        long count = repository.countByUserId(user.getId());
        if (count <= MAX_STORED_MESSAGES) {
            return;
        }
        List<Long> idsToKeep = repository.findByUserIdOrderByIdDesc(user.getId(),
                        PageRequest.of(0, MAX_STORED_MESSAGES))
                .stream()
                .map(ChatMessage::getId)
                .toList();
        repository.deleteByUserIdAndIdNotIn(user.getId(), idsToKeep);
        log.debug("Pruned chat history of user {} from {} to {} messages", username, count, idsToKeep.size());
    }

    private static Message toSpringAiMessage(ChatMessage message) {
        return message.getRole() == ChatRole.USER
                ? new UserMessage(message.getContent())
                : new AssistantMessage(message.getContent());
    }

    private User user(String username) {
        return userService.findByUsername(username).orElseThrow();
    }

}
