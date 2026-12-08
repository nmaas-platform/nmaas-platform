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

class OpenAiMonitorServiceTest {

    private static final String MODELS_RESPONSE = """
            {"data":[{"id":"gpt-4o-mini"}]}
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
    void shouldReportSuccessWhenOpenAiEndpointResponds() {
        AtomicReference<String> requestMethod = new AtomicReference<>();
        AtomicReference<String> requestPath = new AtomicReference<>();
        this.startServer(200, exchange -> {
            requestMethod.set(exchange.getRequestMethod());
            requestPath.set(exchange.getRequestURI().getPath());
        });

        this.monitorService("openai", this.serverUrl() + "/v1", "").checkStatus();

        assertThat(requestMethod.get()).isEqualTo("GET");
        assertThat(requestPath.get()).isEqualTo("/v1/models");
        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OPENAI), eq(MonitorStatus.SUCCESS));
    }

    @Test
    void shouldAppendV1SuffixWhenBaseUrlDoesNotEndWithIt() {
        AtomicReference<String> requestPath = new AtomicReference<>();
        this.startServer(200, exchange -> requestPath.set(exchange.getRequestURI().getPath()));

        this.monitorService("openai", this.serverUrl(), "").checkStatus();

        assertThat(requestPath.get()).isEqualTo("/v1/models");
        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OPENAI), eq(MonitorStatus.SUCCESS));
    }

    @Test
    void shouldSendApiKeyWhenProvided() {
        AtomicReference<String> authorizationHeader = new AtomicReference<>();
        this.startServer(200, exchange ->
                authorizationHeader.set(exchange.getRequestHeaders().getFirst("Authorization")));

        this.monitorService("openai", this.serverUrl() + "/v1", "test-key").checkStatus();

        assertThat(authorizationHeader.get()).isEqualTo("Bearer test-key");
        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OPENAI), eq(MonitorStatus.SUCCESS));
    }

    @Test
    void shouldNotSendApiKeyWhenEmpty() {
        AtomicReference<String> authorizationHeader = new AtomicReference<>();
        this.startServer(200, exchange ->
                authorizationHeader.set(exchange.getRequestHeaders().getFirst("Authorization")));

        this.monitorService("openai", this.serverUrl() + "/v1", "").checkStatus();

        assertThat(authorizationHeader.get()).isNull();
        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OPENAI), eq(MonitorStatus.SUCCESS));
    }

    @Test
    void shouldReportFailureWhenOpenAiEndpointRespondsWithError() {
        this.startServer(500, exchange -> { });

        this.monitorService("openai", this.serverUrl() + "/v1", "").checkStatus();

        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OPENAI), eq(MonitorStatus.FAILURE));
    }

    @Test
    void shouldReportFailureWhenOpenAiEndpointIsUnreachable() {
        String url = "http://localhost:" + this.closedPort();

        this.monitorService("openai", url, "").checkStatus();

        verify(this.monitorManager).updateMonitorEntry(any(Date.class), eq(ServiceType.OPENAI), eq(MonitorStatus.FAILURE));
    }

    @Test
    void shouldSkipStatusCheckWhenOpenAiIsNotSelectedChatModel() {
        this.monitorService("ollama", "https://api.openai.com/v1", "").checkStatus();

        verify(this.monitorManager, never()).updateMonitorEntry(any(Date.class), any(ServiceType.class), any(MonitorStatus.class));
    }

    @Test
    void shouldBeSchedulableWhenOpenAiIsSelectedChatModel() {
        assertThat(this.monitorService("openai", "https://api.openai.com/v1", "").schedulable()).isTrue();
    }

    @Test
    void shouldNotBeSchedulableWhenOpenAiIsNotSelectedChatModel() {
        assertThat(this.monitorService("none", "https://api.openai.com/v1", "").schedulable()).isFalse();
    }

    @Test
    void shouldReturnOpenAiServiceType() {
        assertThat(this.monitorService("openai", "https://api.openai.com/v1", "").getServiceType()).isEqualTo(ServiceType.OPENAI);
    }

    private OpenAiMonitorService monitorService(String chatModel, String baseUrl, String apiKey) {
        return new OpenAiMonitorService(this.monitorManager, chatModel, baseUrl, apiKey, false);
    }

    private String serverUrl() {
        return "http://localhost:" + this.server.getAddress().getPort();
    }

    private void startServer(int status, ThrowingConsumer<com.sun.net.httpserver.HttpExchange> requestHandler) {
        try {
            this.server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            this.server.createContext("/v1/models", exchange -> {
                requestHandler.accept(exchange);
                byte[] response = status == 200 ? MODELS_RESPONSE.getBytes(StandardCharsets.UTF_8) : new byte[0];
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
            throw new IllegalStateException("Unable to start test OpenAI endpoint", e);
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
