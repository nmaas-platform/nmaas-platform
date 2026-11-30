package net.geant.nmaas.monitor.targets;

import com.sun.net.httpserver.HttpServer;
import net.geant.nmaas.monitor.MonitorManager;
import net.geant.nmaas.monitor.MonitorStatus;
import net.geant.nmaas.monitor.ServiceType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class McpMonitorServiceTest {

    private static final String MCP_SERVER_RESPONSE = """
            {"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2025-06-18","capabilities":{},"serverInfo":{"name":"nmaas-mcp-server","version":"1.2.0"}}}
            """;

    private final MonitorManager monitorManager = mock(MonitorManager.class);

    private HttpServer server;

    @AfterEach
    void tearDown() {
        if (this.server != null) {
            this.server.stop(0);
        }
    }

    @Test
    void shouldReportSuccessWhenMcpServerResponds() {
        AtomicReference<String> requestMethod = new AtomicReference<>();
        AtomicReference<String> requestPath = new AtomicReference<>();
        this.startServer(200, exchange -> {
            requestMethod.set(exchange.getRequestMethod());
            requestPath.set(exchange.getRequestURI().getPath());
        });

        this.monitorService(true, this.serverUrl()).checkStatus();

        assertThat(requestMethod.get()).isEqualTo("POST");
        assertThat(requestPath.get()).isEqualTo("/mcp");
        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.MCP), eq(MonitorStatus.SUCCESS));
    }

    @Test
    void shouldReportFailureWhenMcpServerRespondsWithError() {
        this.startServer(500, exchange -> { });

        this.monitorService(true, this.serverUrl()).checkStatus();

        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.MCP), eq(MonitorStatus.FAILURE));
    }

    @Test
    void shouldReportFailureWhenMcpServerIsUnreachable() {
        String url = "http://localhost:" + this.closedPort();

        this.monitorService(true, url).checkStatus();

        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.MCP), eq(MonitorStatus.FAILURE));
    }

    @Test
    void shouldSkipStatusCheckWhenMcpClientIsDisabled() {
        this.monitorService(false, "http://localhost:9001").checkStatus();

        verify(this.monitorManager, never()).updateMonitorEntry(any(Date.class), any(ServiceType.class), any(MonitorStatus.class));
    }

    @Test
    void shouldBeSchedulableWhenMcpClientIsEnabled() {
        assertThat(this.monitorService(true, "http://localhost:9001").schedulable()).isTrue();
    }

    @Test
    void shouldNotBeSchedulableWhenMcpClientIsDisabled() {
        assertThat(this.monitorService(false, "http://localhost:9001").schedulable()).isFalse();
    }

    @Test
    void shouldReturnMcpServiceType() {
        assertThat(this.monitorService(true, "http://localhost:9001").getServiceType()).isEqualTo(ServiceType.MCP);
    }

    private McpMonitorService monitorService(boolean enabled, String url) {
        return new McpMonitorService(this.monitorManager, enabled, url, "/mcp");
    }

    private String serverUrl() {
        return "http://localhost:" + this.server.getAddress().getPort();
    }

    private void startServer(int status, ThrowingConsumer<com.sun.net.httpserver.HttpExchange> requestHandler) {
        try {
            this.server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            this.server.createContext("/mcp", exchange -> {
                requestHandler.accept(exchange);
                byte[] response = status == 200 ? MCP_SERVER_RESPONSE.getBytes(StandardCharsets.UTF_8) : new byte[0];
                if (status == 200) {
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                }
                exchange.sendResponseHeaders(status, response.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(response);
                }
            });
            this.server.start();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to start test MCP server", e);
        }
    }

    private int closedPort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (Exception e) {
            throw new IllegalStateException("Unable to reserve port", e);
        }
    }

    @FunctionalInterface
    private interface ThrowingConsumer<T> {

        void accept(T value) throws java.io.IOException;

    }

}
