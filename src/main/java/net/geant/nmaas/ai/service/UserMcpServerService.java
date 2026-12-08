package net.geant.nmaas.ai.service;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.ai.exception.McpServersLimitExceededException;
import net.geant.nmaas.ai.mcp.DecryptedMcpServer;
import net.geant.nmaas.ai.mcp.UserMcpClientRegistry;
import net.geant.nmaas.ai.model.UserMcpServer;
import net.geant.nmaas.ai.repository.UserMcpServerRepository;
import net.geant.nmaas.api.dto.ai.UserMcpServerInputDto;
import net.geant.nmaas.api.dto.ai.UserMcpServerTestResultDto;
import net.geant.nmaas.api.dto.ai.UserMcpServerViewDto;
import net.geant.nmaas.api.dto.ai.UserMcpServersStatusDto;
import net.geant.nmaas.portal.api.security.EncryptionService;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.service.ConfigurationManager;
import net.geant.nmaas.portal.service.UserService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.net.URI;
import java.security.GeneralSecurityException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@Slf4j
public class UserMcpServerService {

    private static final DateTimeFormatter UPDATED_AT_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final UserMcpServerRepository repository;
    private final UserService userService;
    private final EncryptionService encryptionService;
    private final ApplicationEventPublisher eventPublisher;
    private final ConfigurationManager configurationManager;
    private final UserMcpClientRegistry clientRegistry;

    public UserMcpServerService(UserMcpServerRepository repository,
                                UserService userService,
                                EncryptionService encryptionService,
                                ApplicationEventPublisher eventPublisher,
                                ConfigurationManager configurationManager,
                                UserMcpClientRegistry clientRegistry) {
        this.repository = repository;
        this.userService = userService;
        this.encryptionService = encryptionService;
        this.eventPublisher = eventPublisher;
        this.configurationManager = configurationManager;
        this.clientRegistry = clientRegistry;
    }

    public UserMcpServersStatusDto getStatus(String username) {
        User user = user(username);
        List<UserMcpServer> servers = repository.findByUserIdOrderByUpdatedAtDesc(user.getId());
        long enabledCount = servers.stream().filter(UserMcpServer::isEnabled).count();
        return new UserMcpServersStatusDto(
                configurationManager.isUserMcpEnabled(),
                configurationManager.getUserMcpServersLimit(),
                enabledCount,
                servers.stream().map(this::toView).toList());
    }

    @Transactional
    public UserMcpServerViewDto create(String username, UserMcpServerInputDto input) {
        validate(input);
        User user = user(username);
        assertNameAvailable(user.getId(), input.name(), null);
        if (input.enabled()) {
            assertCanEnable(user.getId());
        }
        UserMcpServer server = new UserMcpServer();
        server.setUser(user);
        applyInput(server, input);
        UserMcpServerViewDto view = toView(repository.save(server));
        eventPublisher.publishEvent(new UserMcpServersChangedEvent(user.getId(), server.getId()));
        return view;
    }

    @Transactional
    public UserMcpServerViewDto update(String username, Long id, UserMcpServerInputDto input) {
        validate(input);
        User user = user(username);
        UserMcpServer server = ownedServer(user.getId(), id);
        assertNameAvailable(user.getId(), input.name(), id);
        if (input.enabled() && !server.isEnabled()) {
            assertCanEnable(user.getId());
        }
        applyInput(server, input);
        UserMcpServerViewDto view = toView(repository.save(server));
        eventPublisher.publishEvent(new UserMcpServersChangedEvent(user.getId(), server.getId()));
        return view;
    }

    @Transactional
    public void delete(String username, Long id) {
        User user = user(username);
        UserMcpServer server = ownedServer(user.getId(), id);
        repository.delete(server);
        eventPublisher.publishEvent(new UserMcpServersChangedEvent(user.getId(), id));
    }

    /**
     * Verifies the provided server (without saving it) and lists the tools
     * it exposes. When no token is provided and the input carries the id of
     * a saved server, the stored token is reused.
     */
    public UserMcpServerTestResultDto testConnection(String username, UserMcpServerInputDto input) {
        validate(input);
        User user = user(username);
        String token = StringUtils.hasText(input.token()) ? input.token().trim() : null;
        if (token == null && input.id() != null) {
            token = repository.findByIdAndUserId(input.id(), user.getId())
                    .map(this::decryptToken)
                    .orElse(null);
        }
        DecryptedMcpServer decrypted = new DecryptedMcpServer(
                input.id(),
                user.getId(),
                input.name().trim(),
                input.url().trim(),
                token,
                input.skipTlsVerification());
        return clientRegistry.testConnection(decrypted);
    }

    /**
     * Fails when the user has more servers enabled than the current
     * platform-wide limit allows (e.g. after an administrator lowered
     * it). Called before every chat exchange; the chat stays
     * unavailable until the user disables enough servers.
     */
    public void assertEnabledWithinLimit(String username) {
        if (!configurationManager.isUserMcpEnabled()) {
            return;
        }
        User user = user(username);
        long enabled = repository.countByUserIdAndEnabledTrue(user.getId());
        int limit = configurationManager.getUserMcpServersLimit();
        if (enabled > limit) {
            throw new McpServersLimitExceededException(
                    "Too many enabled MCP servers: " + enabled + " active, the current limit is " + limit
                            + ". Disable at least " + (enabled - limit)
                            + " server(s) in the assistant settings of your profile to use the chat.");
        }
    }

    /**
     * Enabled servers of the user in decrypted form (for the MCP client
     * registry). Empty when the feature is switched off platform-wide.
     */
    public List<DecryptedMcpServer> enabledServersFor(String username) {
        if (!configurationManager.isUserMcpEnabled()) {
            return List.of();
        }
        User user = user(username);
        return repository.findByUserIdAndEnabledTrue(user.getId()).stream()
                .map(this::decrypt)
                .toList();
    }

    public DecryptedMcpServer decrypt(UserMcpServer server) {
        return new DecryptedMcpServer(
                server.getId(),
                server.getUser().getId(),
                server.getName(),
                server.getUrl(),
                decryptToken(server),
                server.isSkipTlsVerification());
    }

    private void applyInput(UserMcpServer server, UserMcpServerInputDto input) {
        server.setName(input.name().trim());
        server.setDescription(StringUtils.hasText(input.description()) ? input.description().trim() : null);
        server.setUrl(input.url().trim());
        server.setEnabled(input.enabled());
        server.setSkipTlsVerification(input.skipTlsVerification());
        server.setUpdatedAt(LocalDateTime.now());
        if (StringUtils.hasText(input.token())) {
            server.setAuthToken(encrypt(input.token().trim()));
        }
        // blank token on update keeps the previously stored token
    }

    private void assertCanEnable(Long userId) {
        int limit = configurationManager.getUserMcpServersLimit();
        long enabled = repository.countByUserIdAndEnabledTrue(userId);
        if (enabled >= limit) {
            throw new IllegalArgumentException(
                    "Limit of " + limit + " enabled MCP servers reached. Disable another server first.");
        }
    }

    private void assertNameAvailable(Long userId, String name, Long excludeId) {
        boolean taken = repository.findByUserIdOrderByUpdatedAtDesc(userId).stream()
                .anyMatch(server -> server.getName().equalsIgnoreCase(name.trim())
                        && !server.getId().equals(excludeId));
        if (taken) {
            throw new IllegalArgumentException("A server with this name already exists");
        }
    }

    private UserMcpServer ownedServer(Long userId, Long id) {
        return repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new IllegalArgumentException("MCP server not found"));
    }

    private void validate(UserMcpServerInputDto input) {
        if (input == null || !StringUtils.hasText(input.name())) {
            throw new IllegalArgumentException("Name must not be empty");
        }
        if (input.name().trim().length() > 64) {
            throw new IllegalArgumentException("Name must not be longer than 64 characters");
        }
        if (StringUtils.hasText(input.description()) && input.description().trim().length() > 255) {
            throw new IllegalArgumentException("Description must not be longer than 255 characters");
        }
        if (!StringUtils.hasText(input.url())) {
            throw new IllegalArgumentException("URL must not be empty");
        }
        String url = input.url().trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new IllegalArgumentException("URL must start with http:// or https://");
        }
        if (url.length() > 512) {
            throw new IllegalArgumentException("URL must not be longer than 512 characters");
        }
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("URL is not valid");
        }
        if (uri.getUserInfo() != null) {
            throw new IllegalArgumentException("URL must not contain user credentials");
        }
        if (!StringUtils.hasText(uri.getHost())) {
            throw new IllegalArgumentException("URL must contain a host");
        }
    }

    private UserMcpServerViewDto toView(UserMcpServer server) {
        return new UserMcpServerViewDto(
                server.getId(),
                server.getName(),
                server.getDescription(),
                server.getUrl(),
                StringUtils.hasText(server.getAuthToken()),
                StringUtils.hasText(server.getAuthToken()) ? UserLlmConfigService.mask(decryptToken(server)) : null,
                server.isEnabled(),
                server.isSkipTlsVerification(),
                server.getUpdatedAt() == null ? null : server.getUpdatedAt().format(UPDATED_AT_FORMAT));
    }

    private String decryptToken(UserMcpServer server) {
        if (!StringUtils.hasText(server.getAuthToken())) {
            return null;
        }
        try {
            return encryptionService.decrypt(server.getAuthToken());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Unable to decrypt stored MCP server token", e);
        }
    }

    private String encrypt(String plainText) {
        try {
            return encryptionService.encrypt(plainText);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Unable to encrypt MCP server token", e);
        }
    }

    private User user(String username) {
        return userService.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("User not found: " + username));
    }
}
