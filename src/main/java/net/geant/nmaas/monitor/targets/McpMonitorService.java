package net.geant.nmaas.monitor.targets;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.monitor.MonitorManager;
import net.geant.nmaas.monitor.MonitorService;
import net.geant.nmaas.monitor.MonitorStatus;
import net.geant.nmaas.monitor.ServiceType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;

@Service
@Slf4j
public class McpMonitorService extends MonitorService {

    /**
     * JSON-RPC initialize request defined by the Model Context Protocol,
     * sent to the MCP server endpoint to verify it responds.
     */
    private static final String INITIALIZE_REQUEST = """
            {"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"nmaas-platform-monitor","version":"1.0.0"}}}
            """;

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    private final boolean mcpClientEnabled;

    private final String mcpServerEndpointUrl;

    private final RestClient restClient;

    @Autowired
    public McpMonitorService(MonitorManager monitorManager,
                             @Value("${spring.ai.mcp.client.enabled:false}") boolean mcpClientEnabled,
                             @Value("${spring.ai.mcp.client.streamable-http.connections.nmaas.url:http://localhost:9001}") String mcpServerUrl,
                             @Value("${spring.ai.mcp.client.streamable-http.connections.nmaas.endpoint:/mcp}") String mcpServerEndpoint) {
        super(monitorManager);
        this.mcpClientEnabled = mcpClientEnabled;
        this.mcpServerEndpointUrl = buildEndpointUrl(mcpServerUrl, mcpServerEndpoint);
        this.restClient = buildRestClient();
    }

    @Override
    public void checkStatus() {
        if (!this.mcpClientEnabled) {
            log.warn("MCP client is disabled, skipping MCP server status check");
            return;
        }
        try {
            this.checkMcpServerHealth();
            this.updateMonitorEntry(MonitorStatus.SUCCESS);
            log.trace("MCP server is running");
        } catch (Exception e) {
            this.updateMonitorEntry(MonitorStatus.FAILURE);
            log.error("MCP server is not running -> {}", e.getMessage());
        }
    }

    @Override
    public ServiceType getServiceType() {
        return ServiceType.MCP;
    }

    @Override
    public boolean schedulable() {
        return this.mcpClientEnabled;
    }

    private void checkMcpServerHealth() {
        this.restClient.post()
                .uri(this.mcpServerEndpointUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON, MediaType.TEXT_EVENT_STREAM)
                .body(INITIALIZE_REQUEST)
                .retrieve()
                .toBodilessEntity();
    }

    private static String buildEndpointUrl(String baseUrl, String endpoint) {
        String normalizedBaseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        String normalizedEndpoint = endpoint.startsWith("/") ? endpoint : "/" + endpoint;
        return normalizedBaseUrl + normalizedEndpoint;
    }

    private static RestClient buildRestClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) CONNECT_TIMEOUT.toMillis());
        requestFactory.setReadTimeout((int) READ_TIMEOUT.toMillis());
        return RestClient.builder()
                .requestFactory(requestFactory)
                .build();
    }

}
