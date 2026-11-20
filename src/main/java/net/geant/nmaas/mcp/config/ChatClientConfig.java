package net.geant.nmaas.mcp.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.boot.autoconfigure.condition.AnyNestedCondition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatClientConfig {

    @Bean
    @Conditional(ChatClientConfig.PlatformChatModelEnabled.class)
    ChatClient platformDefaultChatClient(ChatClient.Builder builder, ToolCallbackProvider tools) {
        return builder
                .defaultSystem(ChatPrompts.ASSISTANT_SYSTEM_PROMPT)
                .defaultToolCallbacks(tools.getToolCallbacks())
                .build();
    }

    /**
     * Matches when a platform-provided fallback model is configured
     * ('ollama' or 'openai' profile setting spring.ai.model.chat).
     */
    static class PlatformChatModelEnabled extends AnyNestedCondition {

        PlatformChatModelEnabled() {
            super(ConfigurationPhase.REGISTER_BEAN);
        }

        @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "ollama")
        static class OllamaModelConfigured {
        }

        @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "openai")
        static class OpenAiModelConfigured {
        }
    }
}
