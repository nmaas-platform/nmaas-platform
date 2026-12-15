package net.geant.nmaas.ai.service;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.ai.mcp.UserMcpClientRegistry;
import net.geant.nmaas.ai.model.ChatReply;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
public class ChatService {

    private final UserChatClientFactory chatClientFactory;
    private final UserMcpServerService mcpServerService;
    private final UserMcpClientRegistry mcpClientRegistry;

    public ChatService(UserChatClientFactory chatClientFactory,
                       UserMcpServerService mcpServerService,
                       UserMcpClientRegistry mcpClientRegistry) {
        this.chatClientFactory = chatClientFactory;
        this.mcpServerService = mcpServerService;
        this.mcpClientRegistry = mcpClientRegistry;
    }

    public ChatReply reply(String username, String userMessage, List<Message> conversationContext) {
        ChatClient chatClient = chatClientFactory.getChatClient(username);
        ChatClient.ChatClientRequestSpec promptSpec = chatClient.prompt()
                .messages(conversationContext)
                .user(userMessage);
        ToolCallback[] userMcpTools = userMcpTools(username);
        if (userMcpTools.length > 0) {
            promptSpec = promptSpec.tools((Object[]) userMcpTools);
        }
        ChatResponse response = promptSpec.call().chatResponse();
        assert response != null;
        Usage usage = response.getMetadata().getUsage();
        log.info("Prompt: {}, Completion: {}, Total: {}",
                usage.getPromptTokens(), usage.getCompletionTokens(), usage.getTotalTokens());
        String text = response.getResult().getOutput().getText();
        return new ChatReply(text, usage.getTotalTokens());
    }

    /**
     * Tools exposed by the user's enabled MCP servers. Failures never
     * break the chat - the assistant then runs without them.
     */
    private ToolCallback[] userMcpTools(String username) {
        try {
            return mcpClientRegistry.toolCallbacksFor(mcpServerService.enabledServersFor(username));
        } catch (Exception e) {
            log.warn("Unable to load MCP servers for user {}: {}", username, e.getMessage());
            return new ToolCallback[0];
        }
    }
}
