package net.geant.nmaas.mcp.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatClientConfig {

    /**
     * Platform-provided default chat client. Used as a fallback for users
     * who have not configured their own LLM model.
     */
    @Bean
    ChatClient platformDefaultChatClient(ChatClient.Builder builder, ToolCallbackProvider tools) {
        return builder
                .defaultSystem(ChatPrompts.ASSISTANT_SYSTEM_PROMPT)
                .defaultToolCallbacks(tools.getToolCallbacks())
                .build();
    }
}
