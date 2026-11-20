package net.geant.nmaas.mcp.service;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.api.dto.mcp.LlmProvider;
import net.geant.nmaas.mcp.config.ChatPrompts;
import net.geant.nmaas.mcp.exception.NoChatModelConfiguredException;
import net.geant.nmaas.mcp.llm.DecryptedLlmConfig;
import net.geant.nmaas.mcp.llm.ProviderChatModelFactory;
import net.geant.nmaas.mcp.model.UserLlmConfig;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Resolves the chat client for a given user: their personal (BYO) model
 * when configured, or the platform default model otherwise (when the
 * platform model is enabled via the 'chat' profile).
 * Per-user clients are cached and rebuilt whenever the stored
 * configuration changes.
 */
@Component
@Slf4j
public class UserChatClientFactory {

    private final UserLlmConfigService configService;
    private final ObjectProvider<ChatClient> platformDefaultChatClient;
    private final ToolCallbackProvider toolCallbackProvider;
    private final Map<LlmProvider, ProviderChatModelFactory> providerFactories;
    private final ConcurrentHashMap<Long, CachedChatClient> cache = new ConcurrentHashMap<>();

    public UserChatClientFactory(UserLlmConfigService configService,
                                 ObjectProvider<ChatClient> platformDefaultChatClient,
                                 ToolCallbackProvider toolCallbackProvider,
                                 List<ProviderChatModelFactory> factories) {
        this.configService = configService;
        this.platformDefaultChatClient = platformDefaultChatClient;
        this.toolCallbackProvider = toolCallbackProvider;
        this.providerFactories = factories.stream()
                .collect(Collectors.toMap(ProviderChatModelFactory::provider, Function.identity()));
    }

    public ChatClient getChatClient(String username) {
        return configService.findEnabled(username)
                .map(config -> clientFor(config))
                .orElseGet(this::platformDefaultClient);
    }

    /**
     * The platform-provided fallback client, or a meaningful error when the
     * platform model is disabled and the user has no personal configuration.
     */
    private ChatClient platformDefaultClient() {
        ChatClient client = platformDefaultChatClient.getIfAvailable();
        if (client == null) {
            throw new NoChatModelConfiguredException(
                    "No LLM model is available. Configure your own model in the assistant settings"
                            + " or ask the platform operator to enable the platform model.");
        }
        return client;
    }

    /**
     * Invalidates the cached client of the given user (called after config save/delete).
     */
    @EventListener(UserLlmConfigChangedEvent.class)
    public void onConfigChanged(UserLlmConfigChangedEvent event) {
        if (event.userId() != null) {
            cache.remove(event.userId());
        }
    }

    private ChatClient clientFor(UserLlmConfig config) {
        Long userId = config.getUser().getId();
        String fingerprint = fingerprint(config);
        CachedChatClient cached = cache.get(userId);
        if (cached != null && cached.fingerprint().equals(fingerprint)) {
            return cached.client();
        }
        ChatClient client = buildClient(config);
        cache.put(userId, new CachedChatClient(fingerprint, client));
        return client;
    }

    private ChatClient buildClient(UserLlmConfig config) {
        DecryptedLlmConfig decrypted = configService.decrypt(config);
        ProviderChatModelFactory factory = providerFactories.get(decrypted.provider());
        if (factory == null) {
            throw new IllegalStateException("No factory registered for provider " + decrypted.provider());
        }
        ChatModel chatModel = factory.createChatModel(decrypted);
        log.info("Building chat client for user {} with provider {} and model {}",
                config.getUser().getUsername(), decrypted.provider(), decrypted.model());
        return ChatClient.builder(chatModel)
                .defaultSystem(ChatPrompts.ASSISTANT_SYSTEM_PROMPT)
                .defaultToolCallbacks(toolCallbackProvider.getToolCallbacks())
                .build();
    }

    private String fingerprint(UserLlmConfig config) {
        return String.join("|",
                config.getProvider().name(),
                String.valueOf(config.getModel()),
                String.valueOf(config.getBaseUrl()),
                String.valueOf(config.getApiKey()), // encrypted form changes whenever the key changes
                String.valueOf(config.isEnabled()),
                String.valueOf(config.getUpdatedAt()));
    }

    private record CachedChatClient(String fingerprint, ChatClient client) {
    }
}
