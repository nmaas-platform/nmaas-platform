package net.geant.nmaas.ai.service;

import net.geant.nmaas.ai.exception.NoChatModelConfiguredException;
import net.geant.nmaas.ai.llm.DecryptedLlmConfig;
import net.geant.nmaas.ai.llm.ProviderChatModelFactory;
import net.geant.nmaas.ai.model.UserLlmConfig;
import net.geant.nmaas.api.dto.ai.LlmProviderDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.beans.factory.ObjectProvider;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserChatClientFactoryTest {

    private final UserLlmConfigService configService = mock(UserLlmConfigService.class);
    private final ChatClient platformDefaultChatClient = mock(ChatClient.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<ChatClient> platformDefaultChatClientProvider = mock(ObjectProvider.class);
    private final ToolCallbackProvider toolCallbackProvider = mock(ToolCallbackProvider.class);
    private final ProviderChatModelFactory ollamaFactory = mock(ProviderChatModelFactory.class);

    private UserChatClientFactory underTest;

    @BeforeEach
    void setup() {
        when(toolCallbackProvider.getToolCallbacks()).thenReturn(new ToolCallback[0]);
        when(ollamaFactory.provider()).thenReturn(LlmProviderDto.OLLAMA);
        when(ollamaFactory.createChatModel(any())).thenReturn(mock(ChatModel.class));
        when(configService.decrypt(any(UserLlmConfig.class)))
                .thenReturn(new DecryptedLlmConfig(LlmProviderDto.OLLAMA, "qwen3.8:27b", "http://localhost:11434", null, false));
        when(platformDefaultChatClientProvider.getIfAvailable()).thenReturn(platformDefaultChatClient);
        underTest = new UserChatClientFactory(
                configService, platformDefaultChatClientProvider, toolCallbackProvider, List.of(ollamaFactory));
    }

    @Test
    void shouldReturnPlatformDefaultClientWhenUserHasNoConfig() {
        when(configService.findEnabled("user")).thenReturn(Optional.empty());

        assertSame(platformDefaultChatClient, underTest.getChatClient("user"));
    }

    @Test
    void shouldThrowWhenUserHasNoConfigAndPlatformModelDisabled() {
        when(configService.findEnabled("user")).thenReturn(Optional.empty());
        when(platformDefaultChatClientProvider.getIfAvailable()).thenReturn(null);

        NoChatModelConfiguredException ex = assertThrows(NoChatModelConfiguredException.class,
                () -> underTest.getChatClient("user"));
        assertEquals("No LLM model is available. Configure your own model in the assistant settings"
                + " or ask the platform operator to enable the platform model.", ex.getMessage());
    }

    @Test
    void shouldBuildPersonalClientAndCacheIt() {
        when(configService.findEnabled("user")).thenReturn(Optional.of(config(LocalDateTime.of(2026, 11, 16, 12, 0))));

        ChatClient first = underTest.getChatClient("user");
        ChatClient second = underTest.getChatClient("user");

        assertNotSame(platformDefaultChatClient, first);
        assertSame(first, second); // cached
        verify(ollamaFactory, times(1)).createChatModel(any(DecryptedLlmConfig.class));
    }

    @Test
    void shouldRebuildClientWhenConfigurationChanges() {
        UserLlmConfig before = config(LocalDateTime.of(2026, 11, 16, 12, 0));
        UserLlmConfig after = config(LocalDateTime.of(2026, 11, 16, 13, 30));
        when(configService.findEnabled("user"))
                .thenReturn(Optional.of(before))
                .thenReturn(Optional.of(before))
                .thenReturn(Optional.of(after));

        ChatClient first = underTest.getChatClient("user");
        ChatClient second = underTest.getChatClient("user");
        ChatClient third = underTest.getChatClient("user");

        assertSame(first, second);
        assertNotSame(first, third); // rebuilt after updatedAt changed
        verify(ollamaFactory, times(2)).createChatModel(any(DecryptedLlmConfig.class));
    }

    @Test
    void shouldEvictCacheOnConfigChangedEvent() {
        UserLlmConfig before = config(LocalDateTime.of(2026, 11, 16, 12, 0));
        when(configService.findEnabled("user")).thenReturn(Optional.of(before));

        ChatClient first = underTest.getChatClient("user");
        underTest.onConfigChanged(new UserLlmConfigChangedEvent(42L));
        ChatClient second = underTest.getChatClient("user");

        assertNotSame(first, second);
    }

    private UserLlmConfig config(LocalDateTime updatedAt) {
        net.geant.nmaas.portal.persistence.entity.User user =
                new net.geant.nmaas.portal.persistence.entity.User("user");
        try {
            var idField = user.getClass().getDeclaredField("id");
            idField.setAccessible(true);
            idField.set(user, 42L);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        UserLlmConfig config = new UserLlmConfig();
        config.setUser(user);
        config.setProvider(LlmProviderDto.OLLAMA);
        config.setModel("qwen3.8:27b");
        config.setBaseUrl("http://localhost:11434");
        config.setEnabled(true);
        config.setUpdatedAt(updatedAt);
        return config;
    }
}
