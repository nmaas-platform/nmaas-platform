package net.geant.nmaas.ai.service;


import net.geant.nmaas.ai.llm.DecryptedLlmConfig;
import net.geant.nmaas.ai.llm.ProviderChatModelFactory;
import net.geant.nmaas.ai.model.UserLlmConfig;
import net.geant.nmaas.ai.repository.UserLlmConfigRepository;
import net.geant.nmaas.api.dto.ai.LlmProviderDto;
import net.geant.nmaas.api.dto.ai.UserLlmConfigInputDto;
import net.geant.nmaas.api.dto.ai.UserLlmConfigViewDto;
import net.geant.nmaas.portal.api.security.EncryptionService;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserLlmConfigServiceTest {

    private static final String SECRET_KEY = "0123456789abcdef";
    private static final String ALGORITHM = "AES/GCM/NoPadding";

    private final UserLlmConfigRepository repository = mock(UserLlmConfigRepository.class);
    private final UserService userService = mock(UserService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final ProviderChatModelFactory ollamaFactory = mock(ProviderChatModelFactory.class);
    private final ProviderChatModelFactory openAiFactory = mock(ProviderChatModelFactory.class);

    private UserLlmConfigService underTest;

    private final User user = new User("testuser");

    @BeforeEach
    void setup() {
        when(ollamaFactory.provider()).thenReturn(LlmProviderDto.OLLAMA);
        when(openAiFactory.provider()).thenReturn(LlmProviderDto.OPENAI);
        when(userService.findByUsername("testuser")).thenReturn(Optional.of(user));
        underTest = new UserLlmConfigService(
                repository,
                userService,
                new EncryptionService(SECRET_KEY, ALGORITHM),
                List.of(ollamaFactory, openAiFactory),
                eventPublisher,
                "ollama",
                "platform-default-model",
                "");
    }

    @Test
    void saveShouldEncryptApiKey() {
        when(repository.findByUserId(any())).thenReturn(Optional.empty());
        when(repository.save(any(UserLlmConfig.class))).thenAnswer(inv -> inv.getArgument(0));

        UserLlmConfigViewDto view = underTest.save("testuser",
                new UserLlmConfigInputDto("OLLAMA", "qwen3.8:27b", "http://localhost:11434", "secret-api-key", true, false));

        ArgumentCaptor<UserLlmConfig> captor = ArgumentCaptor.forClass(UserLlmConfig.class);
        verify(repository).save(captor.capture());
        UserLlmConfig saved = captor.getValue();

        assertNotEquals("secret-api-key", saved.getApiKey());
        assertTrue(saved.getApiKey().length() > 50); // IV + ciphertext, base64
        assertEquals(LlmProviderDto.OLLAMA, saved.getProvider());
        assertEquals("qwen3.8:27b", saved.getModel());
        assertEquals("http://localhost:11434", saved.getBaseUrl());
        assertTrue(saved.isEnabled());

        // view must never expose the plain key
        assertTrue(view.hasApiKey());
        assertEquals("secr...-key", view.apiKeyMasked());
        verify(eventPublisher).publishEvent(any(UserLlmConfigChangedEvent.class));
    }

    @Test
    void saveShouldKeepPreviouslyStoredKeyWhenBlankKeyProvided() {
        String originalEncryptedKey = encrypt("original-key");
        UserLlmConfig existing = new UserLlmConfig();
        existing.setUser(user);
        existing.setProvider(LlmProviderDto.OPENAI);
        existing.setModel("gpt-4o");
        existing.setBaseUrl("https://api.openai.com/v1");
        existing.setApiKey(originalEncryptedKey);
        existing.setEnabled(true);
        when(repository.findByUserId(any())).thenReturn(Optional.of(existing));
        when(repository.save(any(UserLlmConfig.class))).thenAnswer(inv -> inv.getArgument(0));

        underTest.save("testuser",
                new UserLlmConfigInputDto("OPENAI", "gpt-4o-mini", null, "", true, false));

        ArgumentCaptor<UserLlmConfig> captor = ArgumentCaptor.forClass(UserLlmConfig.class);
        verify(repository).save(captor.capture());
        assertEquals(originalEncryptedKey, captor.getValue().getApiKey());
        assertEquals("gpt-4o-mini", captor.getValue().getModel());
    }

    @Test
    void saveShouldRejectUnknownProvider() {
        UserLlmConfigInputDto input = new UserLlmConfigInputDto("ANTHROPIC", "claude", null, "key", true, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.save("testuser", input));
        verify(repository, never()).save(any());
    }

    @Test
    void saveShouldRejectMissingModel() {
        UserLlmConfigInputDto input = new UserLlmConfigInputDto("OLLAMA", " ", "http://localhost:11434", null, true, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.save("testuser", input));
    }

    @Test
    void saveShouldRejectMissingBaseUrlForOllama() {
        UserLlmConfigInputDto input = new UserLlmConfigInputDto("OLLAMA", "llama3", null, null, true, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.save("testuser", input));
    }

    @Test
    void saveShouldRejectInvalidBaseUrlScheme() {
        UserLlmConfigInputDto input = new UserLlmConfigInputDto("OLLAMA", "llama3", "ftp://localhost:11434", null, true, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.save("testuser", input));
    }

    @Test
    void saveShouldPersistSkipTlsVerificationFlag() {
        when(repository.findByUserId(any())).thenReturn(Optional.empty());
        when(repository.save(any(UserLlmConfig.class))).thenAnswer(inv -> inv.getArgument(0));

        UserLlmConfigViewDto view = underTest.save("testuser",
                new UserLlmConfigInputDto("OLLAMA", "llama3", "https://self-signed.example.com", null, true, true));

        ArgumentCaptor<UserLlmConfig> captor = ArgumentCaptor.forClass(UserLlmConfig.class);
        verify(repository).save(captor.capture());
        assertTrue(captor.getValue().isSkipTlsVerification());
        assertTrue(view.skipTlsVerification());
    }

    @Test
    void hasEnabledConfigShouldReflectStoredState() {
        UserLlmConfig config = new UserLlmConfig();
        config.setUser(user);
        config.setEnabled(true);
        when(repository.findByUserId(any())).thenReturn(Optional.of(config));
        assertTrue(underTest.hasEnabledConfig("testuser"));

        config.setEnabled(false);
        assertFalse(underTest.hasEnabledConfig("testuser"));

        when(repository.findByUserId(any())).thenReturn(Optional.empty());
        assertFalse(underTest.hasEnabledConfig("testuser"));
    }

    @Test
    void decryptShouldReturnPlainValues() {
        UserLlmConfig config = new UserLlmConfig();
        config.setUser(user);
        config.setProvider(LlmProviderDto.OPENAI);
        config.setModel("gpt-4o");
        config.setBaseUrl("https://api.openai.com/v1");
        config.setApiKey(encrypt("my-key"));

        DecryptedLlmConfig decrypted = underTest.decrypt(config);

        assertEquals(LlmProviderDto.OPENAI, decrypted.provider());
        assertEquals("gpt-4o", decrypted.model());
        assertEquals("my-key", decrypted.apiKey());
    }

    @Test
    void statusShouldReportPlatformFallbackWhenNothingStored() {
        when(repository.findByUserId(any())).thenReturn(Optional.empty());

        var status = underTest.getStatus("testuser");

        assertFalse(status.configured());
        assertNull(status.config());
        assertEquals("OLLAMA", status.platformModel().provider());
        assertEquals("platform-default-model", status.platformModel().model());
    }

    @Test
    void statusShouldReportNoPlatformModelWhenPlatformModelDisabled() {
        UserLlmConfigService byoOnlyService = new UserLlmConfigService(
                repository,
                userService,
                new EncryptionService(SECRET_KEY, ALGORITHM),
                List.of(ollamaFactory, openAiFactory),
                eventPublisher,
                "none",
                "",
                "");
        when(repository.findByUserId(any())).thenReturn(Optional.empty());

        var status = byoOnlyService.getStatus("testuser");

        assertFalse(status.configured());
        assertNull(status.config());
        assertNull(status.platformModel());
    }

    @Test
    void statusShouldReportOpenAiPlatformModelWhenOpenAiProfileActive() {
        UserLlmConfigService openAiPlatformService = new UserLlmConfigService(
                repository,
                userService,
                new EncryptionService(SECRET_KEY, ALGORITHM),
                List.of(ollamaFactory, openAiFactory),
                eventPublisher,
                "openai",
                "",
                "gpt-4o-mini");
        when(repository.findByUserId(any())).thenReturn(Optional.empty());

        var status = openAiPlatformService.getStatus("testuser");

        assertFalse(status.configured());
        assertNull(status.config());
        assertEquals("OPENAI", status.platformModel().provider());
        assertEquals("gpt-4o-mini", status.platformModel().model());
    }

    @Test
    void maskShouldHideKeyBody() {
        assertEquals("sk-1...cdef", UserLlmConfigService.mask("sk-1234567890abcdef"));
        assertEquals("****", UserLlmConfigService.mask("short"));
        assertNull(UserLlmConfigService.mask(null));
    }

    private String encrypt(String plain) {
        try {
            return new EncryptionService(SECRET_KEY, ALGORITHM).encrypt(plain);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
