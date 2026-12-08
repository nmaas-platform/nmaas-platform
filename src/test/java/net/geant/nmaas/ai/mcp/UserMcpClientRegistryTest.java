package net.geant.nmaas.ai.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import net.geant.nmaas.ai.service.UserMcpServersChangedEvent;
import net.geant.nmaas.api.dto.ai.UserMcpServerTestResultDto;
import net.geant.nmaas.portal.service.ConfigurationManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.ToolCallback;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Exercises the registry against a minimal in-process MCP server
 * (JSON-RPC over streamable HTTP), covering the real SDK handshake,
 * client caching, eviction on configuration changes and failure
 * isolation.
 */
class UserMcpClientRegistryTest {

    private final ConfigurationManager configurationManager = mock(ConfigurationManager.class);

    private UserMcpClientRegistry underTest;

    private HttpServer server;
    private String serverUrl;
    private final Map<String, AtomicInteger> requestsByMethod = new ConcurrentHashMap<>();
    private final AtomicReference<String> authorizationHeader = new AtomicReference<>();
    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void startServer() throws IOException {
        when(configurationManager.isUserMcpEnabled()).thenReturn(true);
        underTest = new UserMcpClientRegistry(configurationManager);

        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            try {
                // the client may open a GET stream; a server not offering
                // server-to-client streams answers with 405 (allowed per spec)
                if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                    exchange.sendResponseHeaders(405, -1);
                    return;
                }
                // session termination on close
                if ("DELETE".equalsIgnoreCase(exchange.getRequestMethod())) {
                    exchange.sendResponseHeaders(200, -1);
                    return;
                }
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                JsonNode request = objectMapper.readTree(body);
                String method = request.has("method") ? request.get("method").asText() : "unknown";
                requestsByMethod.computeIfAbsent(method, key -> new AtomicInteger()).incrementAndGet();
                authorizationHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));

                // MCP notifications carry no id and expect no response body
                if (method.startsWith("notifications/")) {
                    exchange.sendResponseHeaders(202, -1);
                    return;
                }
                String id = request.has("id") ? request.get("id").toString() : "0";
                String protocolVersion = request.path("params").path("protocolVersion").asText("2025-06-18");
                String result = switch (method) {
                    case "initialize" -> "{\"protocolVersion\":\"" + protocolVersion
                            + "\",\"capabilities\":{\"tools\":{}},\"serverInfo\":{\"name\":\"test-mcp\",\"version\":\"1.0\"}}";
                    case "tools/list" ->
                            "{\"tools\":[{\"name\":\"echo\",\"description\":\"Echo tool\",\"inputSchema\":{\"type\":\"object\",\"properties\":{}}}]}";
                    default -> "{}";
                };
                byte[] response = ("{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"result\":" + result + "}")
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, response.length);
                exchange.getResponseBody().write(response);
            } finally {
                exchange.close();
            }
        });
        server.start();
        serverUrl = "http://localhost:" + server.getAddress().getPort() + "/mcp";
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private DecryptedMcpServer server(String url) {
        return new DecryptedMcpServer(1L, 42L, "test server", url, null, false);
    }

    private int count(String method) {
        AtomicInteger counter = requestsByMethod.get(method);
        return counter == null ? 0 : counter.get();
    }

    @Test
    void toolCallbacksShouldExposeServerTools() {
        ToolCallback[] callbacks = underTest.toolCallbacksFor(List.of(server(serverUrl)));

        assertEquals(1, callbacks.length);
        assertEquals("echo", callbacks[0].getToolDefinition().name());
    }

    @Test
    void toolCallbacksShouldSendBearerToken() {
        DecryptedMcpServer withToken = new DecryptedMcpServer(1L, 42L, "test server", serverUrl, "token-123", false);

        underTest.toolCallbacksFor(List.of(withToken));

        assertEquals("Bearer token-123", authorizationHeader.get());
    }

    @Test
    void clientsShouldBeCachedBetweenCalls() {
        underTest.toolCallbacksFor(List.of(server(serverUrl)));
        assertEquals(1, count("initialize"));
        assertEquals(1, count("tools/list"));

        underTest.toolCallbacksFor(List.of(server(serverUrl)));
        // the cached client is reused: no second initialize handshake
        assertEquals(1, count("initialize"));
        assertEquals(2, count("tools/list"));
    }

    @Test
    void changedConfigurationShouldRebuildClient() {
        underTest.toolCallbacksFor(List.of(server(serverUrl)));
        assertEquals(1, count("initialize"));

        underTest.onServersChanged(new UserMcpServersChangedEvent(42L, 1L));
        underTest.toolCallbacksFor(List.of(server(serverUrl)));

        assertEquals(2, count("initialize"));
    }

    @Test
    void unreachableServerShouldBeSkippedWithoutBreakingChat() {
        // a port with no listener: connection refused immediately
        ToolCallback[] callbacks = underTest.toolCallbacksFor(List.of(server("http://localhost:1/mcp")));

        assertEquals(0, callbacks.length);
    }

    @Test
    void noToolsWhenFeatureDisabled() {
        when(configurationManager.isUserMcpEnabled()).thenReturn(false);

        assertEquals(0, underTest.toolCallbacksFor(List.of(server(serverUrl))).length);
        assertEquals(0, count("initialize"));
    }

    @Test
    void testConnectionShouldListTools() {
        UserMcpServerTestResultDto result = underTest.testConnection(server(serverUrl));

        assertTrue(result.success());
        assertEquals(List.of("echo"), result.tools());
    }

    @Test
    void testConnectionShouldReportFailure() {
        UserMcpServerTestResultDto result = underTest.testConnection(server("http://localhost:1/mcp"));

        assertFalse(result.success());
        assertTrue(result.tools().isEmpty());
    }
}
