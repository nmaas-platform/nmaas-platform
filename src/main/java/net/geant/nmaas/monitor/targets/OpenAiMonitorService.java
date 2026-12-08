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
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import javax.net.ssl.SSLContext;
import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Monitors availability of the platform OpenAI-compatible model endpoint,
 * selected with spring.ai.model.chat=openai. Verifies that the endpoint
 * answers the model listing request ({@code GET /v1/models}) used by the
 * platform chat client.
 */
@Service
@Slf4j
public class OpenAiMonitorService extends MonitorService {

    /**
     * Value of spring.ai.model.chat selecting the OpenAI-compatible provider,
     * the same condition that activates the platform OpenAiChatModel bean.
     */
    static final String CHAT_MODEL = "openai";

    private static final String MODELS_PATH = "/models";

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    private final boolean providerSelected;

    private final String modelsUrl;

    private final String apiKey;

    private final RestClient restClient;

    @Autowired
    public OpenAiMonitorService(MonitorManager monitorManager,
                                @Value("${spring.ai.model.chat:none}") String chatModel,
                                @Value("${spring.ai.openai.base-url:https://api.openai.com/v1}") String baseUrl,
                                @Value("${spring.ai.openai.api-key:}") String apiKey,
                                @Value("${spring.ai.openai.skip-tls-verification:false}") boolean skipTlsVerification) {
        super(monitorManager);
        this.providerSelected = CHAT_MODEL.equals(chatModel);
        this.modelsUrl = buildModelsUrl(baseUrl);
        this.apiKey = apiKey;
        this.restClient = RestClient.builder()
                .requestFactory(buildRequestFactory(skipTlsVerification))
                .build();
    }

    @Override
    public void checkStatus() {
        if (!this.providerSelected) {
            log.warn("OpenAI-compatible model is not the selected platform chat model, skipping OpenAI endpoint status check");
            return;
        }
        try {
            this.checkOpenAiEndpointAvailability();
            this.updateMonitorEntry(MonitorStatus.SUCCESS);
            log.trace("OpenAI-compatible endpoint is available");
        } catch (Exception e) {
            this.updateMonitorEntry(MonitorStatus.FAILURE);
            log.error("OpenAI-compatible endpoint is not available -> {}", e.getMessage());
        }
    }

    @Override
    public ServiceType getServiceType() {
        return ServiceType.OPENAI;
    }

    @Override
    public boolean schedulable() {
        return this.providerSelected;
    }

    private void checkOpenAiEndpointAvailability() {
        RestClient.RequestHeadersSpec<?> request = this.restClient.get().uri(this.modelsUrl);
        if (StringUtils.hasText(this.apiKey)) {
            request = request.headers(headers -> headers.setBearerAuth(this.apiKey));
        }
        request.retrieve().toBodilessEntity();
    }

    /**
     * Certificate verification is relaxed only when explicitly enabled in
     * configuration (spring.ai.openai.skip-tls-verification), mirroring the
     * platform OpenAI chat client.
     */
    private static ClientHttpRequestFactory buildRequestFactory(boolean skipTlsVerification) {
        if (!skipTlsVerification) {
            SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
            factory.setConnectTimeout((int) CONNECT_TIMEOUT.toMillis());
            factory.setReadTimeout((int) READ_TIMEOUT.toMillis());
            return factory;
        }
        SSLContext sslContext = LlmHttp.trustAllSslContext(LlmHttp.trustAllManager());
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .sslContext(sslContext)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(READ_TIMEOUT);
        return factory;
    }

    /**
     * Follows the OpenAI SDK convention used by the platform client
     * (OpenAiProviderFactory.normalizeBaseUrl): the base URL ends with /v1.
     */
    private static String buildModelsUrl(String baseUrl) {
        String trimmed = baseUrl == null ? "" : baseUrl.trim();
        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (!trimmed.endsWith("/v1")) {
            trimmed = trimmed + "/v1";
        }
        return trimmed + MODELS_PATH;
    }

}
