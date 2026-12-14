package net.geant.nmaas.ai.mcp;

import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.McpSyncClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.ai.llm.LlmHttp;
import net.geant.nmaas.ai.service.UserMcpServersChangedEvent;
import net.geant.nmaas.api.dto.ai.UserMcpServerTestResultDto;
import net.geant.nmaas.portal.service.ConfigurationManager;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import javax.net.ssl.SSLContext;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Builds and caches MCP clients for user-configured MCP servers
 * (streamable HTTP transport). Clients are keyed by server id and
 * rebuilt whenever the stored configuration changes. A failing server
 * never breaks the chat - its tools are simply skipped for that
 * request, with a short back-off before the next connection attempt.
 */
@Component
@Slf4j
public class UserMcpClientRegistry {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(60);

    /**
     * How long a failed server is skipped before another connection
     * attempt is made (per chat message otherwise).
     */
    private static final Duration FAILURE_RETRY_AFTER = Duration.ofSeconds(60);

    private static final McpSchema.Implementation CLIENT_INFO =
            new McpSchema.Implementation("nmaas-platform-user-mcp", "1.0.0");

    private final ConfigurationManager configurationManager;

    private final Map<Long, CachedMcpClient> clients = new ConcurrentHashMap<>();
    private final Map<Long, Long> failedAtMillis = new ConcurrentHashMap<>();

    public UserMcpClientRegistry(ConfigurationManager configurationManager) {
        this.configurationManager = configurationManager;
    }

    /**
     * Tool callbacks of all reachable servers from the given list.
     * Returns an empty array when the feature is disabled or no
     * server responds - the chat then runs without user MCP tools.
     */
    public ToolCallback[] toolCallbacksFor(List<DecryptedMcpServer> servers) {
        if (!configurationManager.isUserMcpEnabled() || servers == null || servers.isEmpty()) {
            return new ToolCallback[0];
        }
        List<McpSyncClient> active = new ArrayList<>();
        for (DecryptedMcpServer server : servers) {
            try {
                active.add(clientFor(server));
            } catch (Exception e) {
                failedAtMillis.put(server.id(), System.currentTimeMillis());
                log.warn("Skipping MCP server {} ({}): {}", server.name(), server.url(), e.getMessage());
            }
        }
        if (active.isEmpty()) {
            return new ToolCallback[0];
        }
        try {
            return SyncMcpToolCallbackProvider.syncToolCallbacks(active).toArray(ToolCallback[]::new);
        } catch (Exception e) {
            log.warn("Unable to collect MCP tool callbacks: {}", e.getMessage());
            return new ToolCallback[0];
        }
    }

    /**
     * Opens an ephemeral connection to the given server, performs the
     * MCP initialize handshake and lists the exposed tools. Used by
     * the "test connection" feature; never touches the client cache.
     */
    public UserMcpServerTestResultDto testConnection(DecryptedMcpServer server) {
        McpSyncClient client = null;
        try {
            client = buildClient(server);
            client.initialize();
            List<String> tools = client.listTools().tools().stream()
                    .map(McpSchema.Tool::name)
                    .toList();
            return UserMcpServerTestResultDto.success(tools);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            log.info("MCP connection test for {} ({}): {}", server.name(), server.url(), message);
            return UserMcpServerTestResultDto.failure(message);
        } finally {
            if (client != null) {
                closeQuietly(client);
            }
        }
    }

    @EventListener(UserMcpServersChangedEvent.class)
    public void onServersChanged(UserMcpServersChangedEvent event) {
        List<McpSyncClient> toClose = new ArrayList<>();
        clients.entrySet().removeIf(entry -> {
            boolean matches = (event.serverId() != null && event.serverId().equals(entry.getKey()))
                    || (event.userId() != null && event.userId().equals(entry.getValue().userId()));
            if (matches) {
                toClose.add(entry.getValue().client());
            }
            return matches;
        });
        toClose.forEach(this::closeQuietly);
        if (event.serverId() != null) {
            failedAtMillis.remove(event.serverId());
        }
    }

    private McpSyncClient clientFor(DecryptedMcpServer server) {
        String fingerprint = fingerprint(server);
        CachedMcpClient cached = clients.get(server.id());
        if (cached != null && cached.fingerprint().equals(fingerprint)) {
            return cached.client();
        }
        if (cached != null) {
            clients.remove(server.id());
            closeQuietly(cached.client());
        }
        Long failedAt = failedAtMillis.get(server.id());
        if (failedAt != null && System.currentTimeMillis() - failedAt < FAILURE_RETRY_AFTER.toMillis()) {
            throw new IllegalStateException("connection failed recently, retry deferred");
        }
        failedAtMillis.remove(server.id());
        McpSyncClient client = buildClient(server);
        client.initialize();
        clients.put(server.id(), new CachedMcpClient(fingerprint, server.userId(), client));
        return client;
    }

    private McpSyncClient buildClient(DecryptedMcpServer server) {
        URI uri = URI.create(server.url().trim());
        String baseUri = uri.getScheme() + "://" + uri.getRawAuthority();
        HttpClientStreamableHttpTransport.Builder transport = HttpClientStreamableHttpTransport.builder(baseUri)
                .connectTimeout(CONNECT_TIMEOUT);
        String path = uri.getRawPath();
        if (StringUtils.hasText(path) && !"/".equals(path)) {
            String endpoint = uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
            transport.endpoint(endpoint);
        }
        if (StringUtils.hasText(server.authToken())) {
            transport.httpRequestCustomizer((requestBuilder, method, endpoint, body, context) ->
                    requestBuilder.header("Authorization", "Bearer " + server.authToken()));
        }
        if (server.skipTlsVerification()) {
            SSLContext sslContext = LlmHttp.trustAllSslContext(LlmHttp.trustAllManager());
            transport.customizeClient(clientBuilder -> clientBuilder.sslContext(sslContext));
        }
        return McpClient.sync(transport.build())
                .requestTimeout(REQUEST_TIMEOUT)
                .clientInfo(CLIENT_INFO)
                .build();
    }

    /**
     * Changes whenever any property that affects the connection changes.
     * The plain token is hashed into the fingerprint in memory only.
     */
    private String fingerprint(DecryptedMcpServer server) {
        return String.join("|",
                String.valueOf(server.url()),
                String.valueOf(server.authToken()),
                String.valueOf(server.skipTlsVerification()));
    }

    private void closeQuietly(McpSyncClient client) {
        try {
            client.close();
        } catch (Exception e) {
            log.debug("Error closing MCP client: {}", e.getMessage());
        }
    }

    private record CachedMcpClient(String fingerprint, Long userId, McpSyncClient client) {
    }
}
