package net.geant.nmaas.ai.service;

import net.geant.nmaas.ai.exception.McpServersLimitExceededException;
import net.geant.nmaas.ai.mcp.DecryptedMcpServer;
import net.geant.nmaas.ai.mcp.UserMcpClientRegistry;
import net.geant.nmaas.ai.model.UserMcpServer;
import net.geant.nmaas.ai.repository.UserMcpServerRepository;
import net.geant.nmaas.api.dto.ai.UserMcpServerInputDto;
import net.geant.nmaas.api.dto.ai.UserMcpServerTestResultDto;
import net.geant.nmaas.api.dto.ai.UserMcpServersStatusDto;
import net.geant.nmaas.portal.api.security.EncryptionService;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.service.ConfigurationManager;
import net.geant.nmaas.portal.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.security.GeneralSecurityException;
import java.time.LocalDateTime;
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

class UserMcpServerServiceTest {

    private static final String SECRET_KEY = "0123456789abcdef";
    private static final String ALGORITHM = "AES/GCM/NoPadding";

    private final UserMcpServerRepository repository = mock(UserMcpServerRepository.class);
    private final UserService userService = mock(UserService.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final ConfigurationManager configurationManager = mock(ConfigurationManager.class);
    private final UserMcpClientRegistry clientRegistry = mock(UserMcpClientRegistry.class);
    private final EncryptionService encryptionService = new EncryptionService(SECRET_KEY, ALGORITHM);

    private UserMcpServerService underTest;

    private final User user = new User("testuser");

    @BeforeEach
    void setup() {
        when(userService.findByUsername("testuser")).thenReturn(Optional.of(user));
        when(configurationManager.isUserMcpEnabled()).thenReturn(true);
        when(configurationManager.getUserMcpServersLimit()).thenReturn(5);
        underTest = new UserMcpServerService(
                repository,
                userService,
                encryptionService,
                eventPublisher,
                configurationManager,
                clientRegistry);
    }

    private String encrypt(String plain) {
        try {
            return encryptionService.encrypt(plain);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private UserMcpServer stored(Long id, String name, String authToken, boolean enabled) {
        UserMcpServer server = new UserMcpServer();
        server.setId(id);
        server.setUser(user);
        server.setName(name);
        server.setUrl("http://localhost:9001/mcp");
        server.setAuthToken(authToken);
        server.setEnabled(enabled);
        server.setUpdatedAt(LocalDateTime.now());
        return server;
    }

    @Test
    void createShouldEncryptToken() {
        when(repository.findByUserIdOrderByUpdatedAtDesc(any())).thenReturn(List.of());
        when(repository.countByUserIdAndEnabledTrue(any())).thenReturn(0L);
        when(repository.save(any(UserMcpServer.class))).thenAnswer(inv -> {
            UserMcpServer server = inv.getArgument(0);
            server.setId(1L);
            return server;
        });

        var view = underTest.create("testuser",
                new UserMcpServerInputDto(null, "my server", null, "http://localhost:9001/mcp", "secret-token-value", true, false));

        ArgumentCaptor<UserMcpServer> captor = ArgumentCaptor.forClass(UserMcpServer.class);
        verify(repository).save(captor.capture());
        UserMcpServer saved = captor.getValue();

        assertNotEquals("secret-token-value", saved.getAuthToken());
        assertTrue(saved.getAuthToken().length() > 50); // IV + ciphertext, base64
        assertTrue(view.hasToken());
        assertTrue(view.tokenMasked().contains("..."));
        assertFalse(view.tokenMasked().contains("secret-token-value"));
        verify(eventPublisher).publishEvent(new UserMcpServersChangedEvent(user.getId(), 1L));
    }

    @Test
    void createWithoutTokenShouldStoreNull() {
        when(repository.findByUserIdOrderByUpdatedAtDesc(any())).thenReturn(List.of());
        when(repository.countByUserIdAndEnabledTrue(any())).thenReturn(0L);
        when(repository.save(any(UserMcpServer.class))).thenAnswer(inv -> inv.getArgument(0));

        var view = underTest.create("testuser",
                new UserMcpServerInputDto(null, "my server", null, "http://localhost:9001/mcp", null, false, false));

        ArgumentCaptor<UserMcpServer> captor = ArgumentCaptor.forClass(UserMcpServer.class);
        verify(repository).save(captor.capture());
        assertNull(captor.getValue().getAuthToken());
        assertFalse(view.hasToken());
        assertNull(view.tokenMasked());
    }

    @Test
    void updateWithBlankTokenShouldKeepStoredToken() {
        String storedCipher = encrypt("real-token-value");
        UserMcpServer existing = stored(7L, "my server", storedCipher, true);
        when(repository.findByIdAndUserId(7L, user.getId())).thenReturn(Optional.of(existing));
        when(repository.findByUserIdOrderByUpdatedAtDesc(any())).thenReturn(List.of(existing));
        when(repository.save(any(UserMcpServer.class))).thenAnswer(inv -> inv.getArgument(0));

        underTest.update("testuser", 7L,
                new UserMcpServerInputDto(7L, "renamed", null, "http://other:9001/mcp", "  ", true, false));

        ArgumentCaptor<UserMcpServer> captor = ArgumentCaptor.forClass(UserMcpServer.class);
        verify(repository).save(captor.capture());
        assertEquals(storedCipher, captor.getValue().getAuthToken());
        assertEquals("renamed", captor.getValue().getName());
        assertEquals("http://other:9001/mcp", captor.getValue().getUrl());
        verify(eventPublisher).publishEvent(new UserMcpServersChangedEvent(user.getId(), 7L));
    }

    @Test
    void updateOfForeignServerShouldFail() {
        when(repository.findByIdAndUserId(404L, user.getId())).thenReturn(Optional.empty());

        UserMcpServerInputDto input = new UserMcpServerInputDto(404L, "x", null, "http://localhost:9001/mcp", null, false, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.update("testuser", 404L, input));
        verify(repository, never()).save(any());
    }

    @Test
    void duplicateNameShouldFail() {
        UserMcpServer existing = stored(1L, "my server", null, false);
        when(repository.findByUserIdOrderByUpdatedAtDesc(any())).thenReturn(List.of(existing));

        UserMcpServerInputDto input = new UserMcpServerInputDto(null, "My Server", null, "http://localhost:9001/mcp", null, false, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.create("testuser", input));
    }

    @Test
    void enablingBeyondLimitShouldFail() {
        when(repository.findByUserIdOrderByUpdatedAtDesc(any())).thenReturn(List.of());
        when(repository.countByUserIdAndEnabledTrue(any())).thenReturn(5L);
        when(configurationManager.getUserMcpServersLimit()).thenReturn(5);

        UserMcpServerInputDto input = new UserMcpServerInputDto(null, "new server", null, "http://localhost:9001/mcp", null, true, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.create("testuser", input));
    }

    @Test
    void disablingShouldAlwaysBeAllowedBeyondLimit() {
        UserMcpServer existing = stored(1L, "my server", null, true);
        when(repository.findByIdAndUserId(1L, user.getId())).thenReturn(Optional.of(existing));
        when(repository.findByUserIdOrderByUpdatedAtDesc(any())).thenReturn(List.of(existing));
        when(repository.countByUserIdAndEnabledTrue(any())).thenReturn(5L);
        when(repository.save(any(UserMcpServer.class))).thenAnswer(inv -> inv.getArgument(0));

        var view = underTest.update("testuser", 1L,
                new UserMcpServerInputDto(1L, "my server", null, "http://localhost:9001/mcp", null, false, false));

        assertFalse(view.enabled());
    }

    @Test
    void assertEnabledWithinLimitShouldFailWhenLimitLowered() {
        when(repository.countByUserIdAndEnabledTrue(any())).thenReturn(6L);
        when(configurationManager.getUserMcpServersLimit()).thenReturn(5);

        assertThrows(McpServersLimitExceededException.class, () -> underTest.assertEnabledWithinLimit("testuser"));
    }

    @Test
    void assertEnabledWithinLimitShouldPassWithinLimit() {
        when(repository.countByUserIdAndEnabledTrue(any())).thenReturn(5L);
        when(configurationManager.getUserMcpServersLimit()).thenReturn(5);

        underTest.assertEnabledWithinLimit("testuser"); // no exception
    }

    @Test
    void assertEnabledWithinLimitShouldSkipWhenFeatureDisabled() {
        when(configurationManager.isUserMcpEnabled()).thenReturn(false);

        underTest.assertEnabledWithinLimit("testuser"); // no exception, no DB access
        verify(repository, never()).countByUserIdAndEnabledTrue(any());
    }

    @Test
    void getStatusShouldReportSettingsAndMaskedServers() {
        UserMcpServer enabled = stored(1L, "one", encrypt("very-secret-token-value"), true);
        UserMcpServer disabled = stored(2L, "two", null, false);
        when(repository.findByUserIdOrderByUpdatedAtDesc(any())).thenReturn(List.of(enabled, disabled));
        when(configurationManager.isUserMcpEnabled()).thenReturn(true);
        when(configurationManager.getUserMcpServersLimit()).thenReturn(3);

        UserMcpServersStatusDto status = underTest.getStatus("testuser");

        assertTrue(status.featureEnabled());
        assertEquals(3, status.serversLimit());
        assertEquals(1, status.enabledCount());
        assertEquals(2, status.servers().size());
        assertTrue(status.servers().get(0).hasToken());
        assertTrue(status.servers().get(0).tokenMasked().contains("..."));
        assertFalse(status.servers().get(0).tokenMasked().contains("very-secret-token-value"));
        assertFalse(status.servers().get(1).hasToken());
    }

    @Test
    void enabledServersForShouldReturnDecryptedServers() {
        when(repository.findByUserIdAndEnabledTrue(any()))
                .thenReturn(List.of(stored(3L, "one", encrypt("plain-token-value"), true)));

        List<DecryptedMcpServer> servers = underTest.enabledServersFor("testuser");

        assertEquals(1, servers.size());
        assertEquals(3L, servers.get(0).id());
        assertEquals(user.getId(), servers.get(0).userId());
        assertEquals("plain-token-value", servers.get(0).authToken());
        assertEquals("http://localhost:9001/mcp", servers.get(0).url());
    }

    @Test
    void enabledServersForShouldBeEmptyWhenFeatureDisabled() {
        when(configurationManager.isUserMcpEnabled()).thenReturn(false);

        assertTrue(underTest.enabledServersFor("testuser").isEmpty());
        verify(repository, never()).findByUserIdAndEnabledTrue(any());
    }

    @Test
    void testConnectionShouldReuseStoredTokenWhenBlank() {
        when(repository.findByIdAndUserId(9L, user.getId()))
                .thenReturn(Optional.of(stored(9L, "saved", encrypt("stored-plain-token"), true)));
        when(clientRegistry.testConnection(any())).thenReturn(UserMcpServerTestResultDto.success(List.of("echo")));

        underTest.testConnection("testuser",
                new UserMcpServerInputDto(9L, "saved", null, "http://localhost:9001/mcp", "", false, false));

        ArgumentCaptor<DecryptedMcpServer> captor = ArgumentCaptor.forClass(DecryptedMcpServer.class);
        verify(clientRegistry).testConnection(captor.capture());
        assertEquals(9L, captor.getValue().id());
        assertEquals("saved", captor.getValue().name());
        assertEquals("stored-plain-token", captor.getValue().authToken());
    }

    @Test
    void validationShouldRejectInvalidUrls() {
        UserMcpServerInputDto ftpUrl = new UserMcpServerInputDto(null, "s", null, "ftp://host/mcp", null, false, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.create("testuser", ftpUrl));
        UserMcpServerInputDto urlWithCredentials = new UserMcpServerInputDto(null, "s", null, "http://user:pass@host/mcp", null, false, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.create("testuser", urlWithCredentials));
        UserMcpServerInputDto emptyUrl = new UserMcpServerInputDto(null, "s", null, "", null, false, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.create("testuser", emptyUrl));
        UserMcpServerInputDto emptyName = new UserMcpServerInputDto(null, "", null, "http://localhost:9001/mcp", null, false, false);
        assertThrows(IllegalArgumentException.class, () -> underTest.create("testuser", emptyName));
    }
}
