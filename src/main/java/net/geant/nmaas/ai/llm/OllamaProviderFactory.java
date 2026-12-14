package net.geant.nmaas.ai.llm;

import net.geant.nmaas.api.dto.ai.LlmProviderDto;
import net.geant.nmaas.api.dto.mcp.ConnectionTestResultDto;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Builds chat models against Ollama (or Ollama-compatible gateways such as OpenWebUI).
 * An API key is optional and only sent when provided.
 */
@Component
public class OllamaProviderFactory implements ProviderChatModelFactory {

    @Override
    public LlmProviderDto provider() {
        return LlmProviderDto.OLLAMA;
    }

    @Override
    public ChatModel createChatModel(DecryptedLlmConfig config) {
        RestClient.Builder restClientBuilder = RestClient.builder()
                .requestFactory(LlmHttp.requestFactory(config.skipTlsVerification()));
        if (StringUtils.hasText(config.apiKey())) {
            restClientBuilder = restClientBuilder
                    .requestInterceptor((request, body, execution) -> {
                        request.getHeaders().add("Authorization", "Bearer " + config.apiKey());
                        return execution.execute(request, body);
                    });
        }
        OllamaApi ollamaApi = OllamaApi.builder()
                .baseUrl(normalizeBaseUrl(config.baseUrl()))
                .restClientBuilder(restClientBuilder)
                .build();
        return OllamaChatModel.builder()
                .ollamaApi(ollamaApi)
                .options(OllamaChatOptions.builder()
                        .model(config.model())
                        .build())
                .build();
    }

    @Override
    @SuppressWarnings("unchecked")
    public ConnectionTestResultDto testConnection(DecryptedLlmConfig config) {
        String baseUrl = normalizeBaseUrl(config.baseUrl());
        RestClient client = testRestClient(config);
        try {
            Map<String, Object> response = client.get()
                    .uri(baseUrl + "/api/tags")
                    .retrieve()
                    .body(Map.class);
            List<String> models = response == null || response.get("models") == null
                    ? List.of()
                    : ((List<Map<String, Object>>) response.get("models")).stream()
                    .map(m -> String.valueOf(m.get("name")))
                    .filter(StringUtils::hasText)
                    .sorted()
                    .toList();
            return ConnectionTestResultDto.success(models);
        } catch (Exception e) {
            return ConnectionTestResultDto.failure(describeError(e));
        }
    }

    private RestClient testRestClient(DecryptedLlmConfig config) {
        RestClient.Builder builder = RestClient.builder()
                .requestFactory(LlmHttp.requestFactory(config.skipTlsVerification()));
        if (StringUtils.hasText(config.apiKey())) {
            builder.requestInterceptor((request, body, execution) -> {
                request.getHeaders().add("Authorization", "Bearer " + config.apiKey());
                return execution.execute(request, body);
            });
        }
        return builder.build();
    }

    static String normalizeBaseUrl(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            throw new IllegalArgumentException("Base URL is required for the Ollama provider");
        }
        String trimmed = baseUrl.trim();
        if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
            throw new IllegalArgumentException("Base URL must start with http:// or https://");
        }
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    static String describeError(Exception e) {
        String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return message.length() > 300 ? message.substring(0, 300) : message;
    }
}
