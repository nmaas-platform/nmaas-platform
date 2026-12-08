package net.geant.nmaas.ai.llm;

import net.geant.nmaas.api.dto.ai.LlmProviderDto;
import net.geant.nmaas.api.dto.mcp.ConnectionTestResultDto;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import javax.net.ssl.SSLContext;
import javax.net.ssl.X509TrustManager;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Builds chat models against any OpenAI-compatible endpoint
 * (OpenAI, OpenRouter, Groq, DeepSeek, vLLM, LM Studio, ...).
 * The base URL is normalized to end with /v1, following the OpenAI SDK convention.
 */
@Component
public class OpenAiProviderFactory implements ProviderChatModelFactory {

    static final String DEFAULT_BASE_URL = "https://api.openai.com/v1";

    private static final Duration REQUEST_TIMEOUT = Duration.ofMinutes(10);

    /**
     * Relaxes TLS verification of the underlying OkHttp client of the OpenAI Java SDK
     * for endpoints with self-signed certificates.
     */
    private static final OpenAiHttpClientBuilderCustomizer SKIP_TLS_CUSTOMIZER = builder -> {
        X509TrustManager trustManager = LlmHttp.trustAllManager();
        SSLContext sslContext = LlmHttp.trustAllSslContext(trustManager);
        builder.sslSocketFactory(sslContext.getSocketFactory()).trustManager(trustManager);
    };

    @Override
    public LlmProviderDto provider() {
        return LlmProviderDto.OPENAI;
    }

    @Override
    public ChatModel createChatModel(DecryptedLlmConfig config) {
        String baseUrl = normalizeBaseUrl(StringUtils.hasText(config.baseUrl())
                ? config.baseUrl()
                : DEFAULT_BASE_URL);
        // all connection parameters live on the options: the model builder derives
        // both the sync and the async OpenAI SDK client from them
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(config.model())
                .baseUrl(baseUrl)
                // an empty api key switches the clients into no-auth mode
                // (the Authorization header is stripped from every request)
                .apiKey(StringUtils.hasText(config.apiKey()) ? config.apiKey() : "")
                .timeout(REQUEST_TIMEOUT)
                .maxRetries(2)
                .build();
        OpenAiChatModel.Builder builder = OpenAiChatModel.builder().options(options);
        if (config.skipTlsVerification()) {
            builder.httpClientBuilderCustomizer(SKIP_TLS_CUSTOMIZER);
        }
        return builder.build();
    }

    @Override
    @SuppressWarnings("unchecked")
    public ConnectionTestResultDto testConnection(DecryptedLlmConfig config) {
        String baseUrl = normalizeBaseUrl(StringUtils.hasText(config.baseUrl())
                ? config.baseUrl()
                : DEFAULT_BASE_URL);
        RestClient.Builder builder = RestClient.builder()
                .requestFactory(LlmHttp.requestFactory(config.skipTlsVerification()));
        if (StringUtils.hasText(config.apiKey())) {
            builder = builder.requestInterceptor((request, body, execution) -> {
                request.getHeaders().add("Authorization", "Bearer " + config.apiKey());
                return execution.execute(request, body);
            });
        }
        try {
            Map<String, Object> response = builder.build().get()
                    .uri(baseUrl + "/models")
                    .retrieve()
                    .body(Map.class);
            List<String> models = response == null || response.get("data") == null
                    ? List.of()
                    : ((List<Map<String, Object>>) response.get("data")).stream()
                    .map(m -> String.valueOf(m.get("id")))
                    .filter(StringUtils::hasText)
                    .sorted()
                    .toList();
            return ConnectionTestResultDto.success(models);
        } catch (Exception e) {
            return ConnectionTestResultDto.failure(OllamaProviderFactory.describeError(e));
        }
    }

    public static String normalizeBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            return DEFAULT_BASE_URL;
        }
        String trimmed = baseUrl.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            throw new IllegalArgumentException("Base URL must start with http:// or https://");
        }
        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.endsWith("/v1") ? trimmed : trimmed + "/v1";
    }
}
