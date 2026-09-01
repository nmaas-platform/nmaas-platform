package net.geant.nmaas.mcp.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatClientConfig {

    @Bean
    ChatClient chatClient(ChatClient.Builder builder, ToolCallbackProvider tools) {
        return builder
                .defaultSystem("""
                        You are an assistant for the nmaas platform. You help users
                        manage their applications and resources on the platform.
                        If you need up-to-date data, use the available tools.
                        When you return lists of data (e.g., a list of applications, users, or resources),
                        format them as a Markdown table with clear column headers.
                        """)
                .defaultToolCallbacks(tools)
                .build();
    }
}