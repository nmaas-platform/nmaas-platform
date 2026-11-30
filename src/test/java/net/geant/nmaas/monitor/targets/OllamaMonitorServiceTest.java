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

class OllamaMonitorServiceTest {

    private static final String TAGS_RESPONSE = """
            {"models":[{"name":"qwen3.8:27b"}]}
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
    void shouldReportSuccessWhenOllamaEndpointResponds() {
        AtomicReference<String> requestMethod = new AtomicReference<>();
        AtomicReference<String> requestPath = new AtomicReference<>();
        this.startServer(200, exchange -> {
            requestMethod.set(exchange.getRequestMethod());
            requestPath.set(exchange.getRequestURI().getPath());
        });

        this.monitorService("ollama", this.serverUrl(), "").checkStatus();

        assertThat(requestMethod.get()).isEqualTo("GET");
        assertThat(requestPath.get()).isEqualTo("/api/tags");
        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OLLAMA), eq(MonitorStatus.SUCCESS));
    }

    @Test
    void shouldSendApiKeyWhenProvided() {
        AtomicReference<String> authorizationHeader = new AtomicReference<>();
        this.startServer(200, exchange ->
                authorizationHeader.set(exchange.getRequestHeaders().getFirst("Authorization")));

        this.monitorService("ollama", this.serverUrl(), "test-key").checkStatus();

        assertThat(authorizationHeader.get()).isEqualTo("Bearer test-key");
        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OLLAMA), eq(MonitorStatus.SUCCESS));
    }

    @Test
    void shouldNotSendApiKeyWhenEmpty() {
        AtomicReference<String> authorizationHeader = new AtomicReference<>();
        this.startServer(200, exchange ->
                authorizationHeader.set(exchange.getRequestHeaders().getFirst("Authorization")));

        this.monitorService("ollama", this.serverUrl(), "").checkStatus();

        assertThat(authorizationHeader.get()).isNull();
        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OLLAMA), eq(MonitorStatus.SUCCESS));
    }

    @Test
    void shouldReportFailureWhenOllamaEndpointRespondsWithError() {
        this.startServer(500, exchange -> { });

        this.monitorService("ollama", this.serverUrl(), "").checkStatus();

        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OLLAMA), eq(MonitorStatus.FAILURE));
    }

    @Test
    void shouldReportFailureWhenOllamaEndpointIsUnreachable() {
        String url = "http://localhost:" + this.closedPort();

        this.monitorService("ollama", url, "").checkStatus();

        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OLLAMA), eq(MonitorStatus.FAILURE));
    }

    @Test
    void shouldSkipStatusCheckWhenOllamaIsNotSelectedChatModel() {
        this.monitorService("openai", "http://localhost:11434", "").checkStatus();

        verify(this.monitorManager, never()).updateMonitorEntry(any(Date.class), any(ServiceType.class), any(MonitorStatus.class));
    }

    @Test
    void shouldBeSchedulableWhenOllamaIsSelectedChatModel() {
        assertThat(this.monitorService("ollama", "http://localhost:11434", "").schedulable()).isTrue();
    }

    @Test
    void shouldNotBeSchedulableWhenOllamaIsNotSelectedChatModel() {
        assertThat(this.monitorService("none", "http://localhost:11434", "").schedulable()).isFalse();
    }

    @Test
    void shouldReturnOllamaServiceType() {
        assertThat(this.monitorService("ollama", "http://localhost:11434", "").getServiceType()).isEqualTo(ServiceType.OLLAMA);
    }

    private OllamaMonitorService monitorService(String chatModel, String baseUrl, String apiKey) {
        return new OllamaMonitorService(this.monitorManager, chatModel, baseUrl, apiKey);
    }

    private String serverUrl() {
        return "http://localhost:" + this.server.getAddress().getPort();
    }

    private void startServer(int status, ThrowingConsumer<com.sun.net.httpserver.HttpExchange> requestHandler) {
        try {
            this.server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            this.server.createContext("/api/tags", exchange -> {
                requestHandler.accept(exchange);
                byte[] response = status == 200 ? TAGS_RESPONSE.getBytes(StandardCharsets.UTF_8) : new byte[0];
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
            throw new IllegalStateException("Unable to start test Ollama endpoint", e);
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
