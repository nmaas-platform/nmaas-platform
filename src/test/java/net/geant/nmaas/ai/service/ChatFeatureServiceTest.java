package net.geant.nmaas.ai.service;

import net.geant.nmaas.ai.exception.ChatFeatureDisabledException;
import net.geant.nmaas.ai.exception.UserMcpFeatureDisabledException;
import net.geant.nmaas.portal.service.ConfigurationManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChatFeatureServiceTest {

    private final ConfigurationManager configurationManager = mock(ConfigurationManager.class);

    private ChatFeatureService chatFeatureService;

    @BeforeEach
    void setup() {
        this.chatFeatureService = new ChatFeatureService(configurationManager);
    }

    @Test
    void shouldPassWhenChatEnabled() {
        when(configurationManager.isChatEnabled()).thenReturn(true);

        assertDoesNotThrow(() -> chatFeatureService.assertChatEnabled());
    }

    @Test
    void shouldThrowWhenChatDisabled() {
        when(configurationManager.isChatEnabled()).thenReturn(false);

        assertThrows(ChatFeatureDisabledException.class, () -> chatFeatureService.assertChatEnabled());
    }

    @Test
    void shouldPassWhenUserMcpEnabled() {
        when(configurationManager.isUserMcpEnabled()).thenReturn(true);

        assertDoesNotThrow(() -> chatFeatureService.assertUserMcpEnabled());
    }

    @Test
    void shouldThrowWhenUserMcpDisabled() {
        when(configurationManager.isUserMcpEnabled()).thenReturn(false);

        assertThrows(UserMcpFeatureDisabledException.class, () -> chatFeatureService.assertUserMcpEnabled());
    }
}
