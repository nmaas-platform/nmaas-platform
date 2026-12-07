package net.geant.nmaas.ai.service;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.ai.model.ChatReply;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class ChatService {

    private final UserChatClientFactory chatClientFactory;

    public ChatService(UserChatClientFactory chatClientFactory) {
        this.chatClientFactory = chatClientFactory;
    }

    public ChatReply reply(String username, String userMessage, List<Message> conversationContext) {
        ChatClient chatClient = chatClientFactory.getChatClient(username);
        ChatResponse response = chatClient.prompt()
                .messages(conversationContext)
                .user(userMessage)
                .call()
                .chatResponse();
        assert response != null;
        Usage usage = response.getMetadata().getUsage();
        log.info("Prompt: {}, Completion: {}, Total: {}",
                usage.getPromptTokens(), usage.getCompletionTokens(), usage.getTotalTokens());
        String text = response.getResult().getOutput().getText();
        return new ChatReply(text, usage.getTotalTokens());
    }
}
