package net.geant.nmaas.ai.service;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.ai.llm.DecryptedLlmConfig;
import net.geant.nmaas.ai.llm.ProviderChatModelFactory;
import net.geant.nmaas.ai.model.UserLlmConfig;
import net.geant.nmaas.ai.repository.UserLlmConfigRepository;
import net.geant.nmaas.api.dto.ai.LlmProviderDto;
import net.geant.nmaas.api.dto.ai.PlatformModelInfoDto;
import net.geant.nmaas.api.dto.ai.UserLlmConfigInputDto;
import net.geant.nmaas.api.dto.ai.UserLlmConfigStatusDto;
import net.geant.nmaas.api.dto.ai.UserLlmConfigViewDto;
import net.geant.nmaas.api.dto.mcp.ConnectionTestResultDto;
import net.geant.nmaas.portal.api.security.EncryptionService;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.service.UserService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.GeneralSecurityException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class UserLlmConfigService {

    private static final DateTimeFormatter UPDATED_AT_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final UserLlmConfigRepository repository;
    private final UserService userService;
    private final EncryptionService encryptionService;
    private final Map<LlmProviderDto, ProviderChatModelFactory> providerFactories;
    private final ApplicationEventPublisher eventPublisher;

    private final String platformChatModel;
    private final String platformOllamaModel;
    private final String platformOpenAiModel;

    public UserLlmConfigService(UserLlmConfigRepository repository,
                                UserService userService,
                                EncryptionService encryptionService,
                                java.util.List<ProviderChatModelFactory> factories,
                                ApplicationEventPublisher eventPublisher,
                                @Value("${spring.ai.model.chat:none}") String platformChatModel,
                                @Value("${spring.ai.ollama.chat.model:}") String platformOllamaModel,
                                @Value("${spring.ai.openai.chat.model:}") String platformOpenAiModel) {
        this.repository = repository;
        this.userService = userService;
        this.encryptionService = encryptionService;
        this.providerFactories = factories.stream()
                .collect(Collectors.toMap(ProviderChatModelFactory::provider, Function.identity()));
        this.eventPublisher = eventPublisher;
        this.platformChatModel = platformChatModel;
        this.platformOllamaModel = platformOllamaModel;
        this.platformOpenAiModel = platformOpenAiModel;
    }

    public UserLlmConfigStatusDto getStatus(String username) {
        User user = user(username);
        Optional<UserLlmConfig> config = repository.findByUserId(user.getId());
        return new UserLlmConfigStatusDto(
                config.filter(UserLlmConfig::isEnabled).isPresent(),
                config.map(this::toView).orElse(null),
                platformModelInfo());
    }

    /**
     * Details of the platform-provided fallback model, or null when the
     * platform model is disabled (BYO-only mode without the 'ollama'/'openai'
     * profile).
     */
    private PlatformModelInfoDto platformModelInfo() {
        if ("ollama".equals(platformChatModel)) {
            return new PlatformModelInfoDto(LlmProviderDto.OLLAMA.name(), platformOllamaModel);
        }
        if ("openai".equals(platformChatModel)) {
            return new PlatformModelInfoDto(LlmProviderDto.OPENAI.name(), platformOpenAiModel);
        }
        return null;
    }

    public boolean hasEnabledConfig(String username) {
        User user = user(username);
        return repository.findByUserId(user.getId())
                .map(UserLlmConfig::isEnabled)
                .orElse(false);
    }

    public Optional<UserLlmConfig> findEnabled(String username) {
        User user = user(username);
        return repository.findByUserId(user.getId())
                .filter(UserLlmConfig::isEnabled);
    }

    @Transactional
    public UserLlmConfigViewDto save(String username, UserLlmConfigInputDto input) {
        LlmProviderDto provider = parseProvider(input.provider());
        validate(provider, input);

        User user = user(username);
        UserLlmConfig config = repository.findByUserId(user.getId())
                .orElseGet(() -> {
                    UserLlmConfig created = new UserLlmConfig();
                    created.setUser(user);
                    return created;
                });

        config.setProvider(provider);
        config.setModel(input.model().trim());
        config.setBaseUrl(StringUtils.hasText(input.baseUrl()) ? input.baseUrl().trim() : null);
        config.setEnabled(input.enabled());
        config.setSkipTlsVerification(input.skipTlsVerification());
        config.setUpdatedAt(LocalDateTime.now());

        if (StringUtils.hasText(input.apiKey())) {
            config.setApiKey(encrypt(input.apiKey().trim()));
        } else if (config.getApiKey() == null && provider.isRequiresApiKey()) {
            throw new IllegalArgumentException("API key is required for the " + provider.getLabel() + " provider");
        }
        // blank apiKey on update keeps the previously stored key

        UserLlmConfigViewDto view = toView(repository.save(config));
        eventPublisher.publishEvent(new UserLlmConfigChangedEvent(user.getId()));
        return view;
    }

    @Transactional
    public void delete(String username) {
        User user = user(username);
        repository.deleteByUserId(user.getId());
        eventPublisher.publishEvent(new UserLlmConfigChangedEvent(user.getId()));
    }

    public ConnectionTestResultDto testConnection(String username, UserLlmConfigInputDto input) {
        LlmProviderDto provider = parseProvider(input.provider());
        validate(provider, input);

        String apiKey = StringUtils.hasText(input.apiKey())
                ? input.apiKey().trim()
                : storedApiKey(username); // re-test saved config without re-entering the key

        if (provider.isRequiresApiKey() && !StringUtils.hasText(apiKey)) {
            throw new IllegalArgumentException("API key is required for the " + provider.getLabel() + " provider");
        }

        DecryptedLlmConfig decrypted = new DecryptedLlmConfig(
                provider,
                input.model() == null ? null : input.model().trim(),
                StringUtils.hasText(input.baseUrl()) ? input.baseUrl().trim() : null,
                apiKey,
                input.skipTlsVerification());
        return providerFactories.get(provider).testConnection(decrypted);
    }

    public DecryptedLlmConfig decrypt(UserLlmConfig config) {
        return new DecryptedLlmConfig(
                config.getProvider(),
                config.getModel(),
                config.getBaseUrl(),
                decryptApiKey(config),
                config.isSkipTlsVerification());
    }

    private String storedApiKey(String username) {
        User user = user(username);
        return repository.findByUserId(user.getId())
                .map(this::decryptApiKey)
                .orElse(null);
    }

    private String decryptApiKey(UserLlmConfig config) {
        if (!StringUtils.hasText(config.getApiKey())) {
            return null;
        }
        try {
            return encryptionService.decrypt(config.getApiKey());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Unable to decrypt stored API key", e);
        }
    }

    private UserLlmConfigViewDto toView(UserLlmConfig config) {
        return new UserLlmConfigViewDto(
                config.getProvider().name(),
                config.getModel(),
                config.getBaseUrl(),
                StringUtils.hasText(config.getApiKey()),
                StringUtils.hasText(config.getApiKey()) ? mask(decryptApiKey(config)) : null,
                config.isEnabled(),
                config.isSkipTlsVerification(),
                config.getUpdatedAt() == null ? null : config.getUpdatedAt().format(UPDATED_AT_FORMAT));
    }

    static String mask(String apiKey) {
        if (apiKey == null) {
            return null;
        }
        if (apiKey.length() <= 8) {
            return "****";
        }
        return apiKey.substring(0, 4) + "..." + apiKey.substring(apiKey.length() - 4);
    }

    private String encrypt(String plainText) {
        try {
            return encryptionService.encrypt(plainText);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Unable to encrypt API key", e);
        }
    }

    private LlmProviderDto parseProvider(String provider) {
        if (!StringUtils.hasText(provider)) {
            throw new IllegalArgumentException("Provider must not be empty");
        }
        return Arrays.stream(LlmProviderDto.values())
                .filter(p -> p.name().equalsIgnoreCase(provider.trim()))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Unsupported provider: " + provider + " (supported: "
                                + Arrays.toString(LlmProviderDto.values()) + ")"));
    }

    private void validate(LlmProviderDto provider, UserLlmConfigInputDto input) {
        if (input == null || !StringUtils.hasText(input.model())) {
            throw new IllegalArgumentException("Model must not be empty");
        }
        if (provider.isRequiresBaseUrl() && !StringUtils.hasText(input.baseUrl())) {
            throw new IllegalArgumentException("Base URL is required for the " + provider.getLabel() + " provider");
        }
        if (StringUtils.hasText(input.baseUrl())
                && !input.baseUrl().trim().startsWith("http://")
                && !input.baseUrl().trim().startsWith("https://")) {
            throw new IllegalArgumentException("Base URL must start with http:// or https://");
        }
    }

    private User user(String username) {
        return userService.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + username));
    }
}
