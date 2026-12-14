package net.geant.nmaas.monitor.targets;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.ai.llm.LlmHttp;
import net.geant.nmaas.monitor.MonitorManager;
import net.geant.nmaas.monitor.MonitorService;
import net.geant.nmaas.monitor.MonitorStatus;
import net.geant.nmaas.monitor.ServiceType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import javax.net.ssl.SSLContext;
import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Monitors availability of the platform Ollama model endpoint, selected with
 * spring.ai.model.chat=ollama. Verifies that the endpoint answers the model
 * listing request ({@code GET /api/tags}) used by the platform chat client.
 */
@Service
@Slf4j
public class OllamaMonitorService extends MonitorService {

    /**
     * Value of spring.ai.model.chat selecting the Ollama provider, the same
     * condition that activates the platform OllamaApi bean.
     */
    static final String CHAT_MODEL = "ollama";

    private static final String TAGS_PATH = "/api/tags";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    private final boolean providerSelected;

    private final String tagsUrl;

    private final String apiKey;

    private final RestClient restClient;

    @Autowired
    public OllamaMonitorService(MonitorManager monitorManager,
                                 @Value("${spring.ai.model.chat:none}") String chatModel,
                                 @Value("${spring.ai.ollama.base-url:http://localhost:11434}") String baseUrl,
                                 @Value("${openwebui.api-key:}") String apiKey) {
        super(monitorManager);
        this.providerSelected = CHAT_MODEL.equals(chatModel);
        this.tagsUrl = buildTagsUrl(baseUrl);
        this.apiKey = apiKey;
        this.restClient = RestClient.builder()
                .requestFactory(buildRequestFactory())
                .build();
    }

    @Override
    public void checkStatus() {
        if (!this.providerSelected) {
            log.warn("Ollama is not the selected platform chat model, skipping Ollama endpoint status check");
            return;
        }
        try {
            this.checkOllamaEndpointAvailability();
            this.updateMonitorEntry(MonitorStatus.SUCCESS);
            log.trace("Ollama endpoint is available");
        } catch (Exception e) {
            this.updateMonitorEntry(MonitorStatus.FAILURE);
            log.error("Ollama endpoint is not available -> {}", e.getMessage());
        }
    }

    @Override
    public ServiceType getServiceType() {
        return ServiceType.OLLAMA;
    }

    @Override
    public boolean schedulable() {
        return this.providerSelected;
    }

    private void checkOllamaEndpointAvailability() {
        RestClient.RequestHeadersSpec<?> request = this.restClient.get().uri(this.tagsUrl);
        if (StringUtils.hasText(this.apiKey)) {
            request = request.headers(headers -> headers.setBearerAuth(this.apiKey));
        }
        request.retrieve().toBodilessEntity();
    }

    /**
     * Mirrors the platform Ollama client (OllamaAuthConfig), which does not
     * verify server certificates, so that endpoints reachable by the chat
     * feature are not reported as broken by the monitor.
     */
    private static ClientHttpRequestFactory buildRequestFactory() {
        SSLContext sslContext = LlmHttp.trustAllSslContext(LlmHttp.trustAllManager());
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .sslContext(sslContext)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(READ_TIMEOUT);
        return factory;
    }

    private static String buildTagsUrl(String baseUrl) {
        String trimmed = baseUrl == null ? "" : baseUrl.trim();
        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed + TAGS_PATH;
    }

}
