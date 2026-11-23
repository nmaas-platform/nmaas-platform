package net.geant.nmaas.mcp.config;

import net.geant.nmaas.mcp.llm.LlmHttp;
import net.geant.nmaas.mcp.llm.OpenAiProviderFactory;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import javax.net.ssl.SSLContext;
import javax.net.ssl.X509TrustManager;
import java.time.Duration;

/**
 * Platform-provided fallback model served through an OpenAI-compatible API
 * (OpenAI, OpenWebUI, vLLM, LM Studio, ...), enabled by the 'openai' profile.
 * Mirrors {@link OllamaAuthConfig}: when disabled (spring.ai.model.chat is
 * not 'openai') no bean is created, so no OpenAI credentials are required.
 */
@Configuration
public class OpenAiModelConfig {

    @Bean
    @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "openai")
    OpenAiChatModel platformOpenAiChatModel(
            @Value("${spring.ai.openai.base-url:https://api.openai.com/v1}") String baseUrl,
            @Value("${spring.ai.openai.api-key:}") String apiKey,
            @Value("${spring.ai.openai.chat.model:gpt-4o-mini}") String model,
            @Value("${spring.ai.openai.skip-tls-verification:false}") boolean skipTlsVerification) {

        // all connection parameters live on the options: the model builder derives
        // both the sync and the async OpenAI SDK client from them
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .model(model)
                .baseUrl(OpenAiProviderFactory.normalizeBaseUrl(baseUrl))
                // an empty api key switches the clients into no-auth mode
                // (for local endpoints like vLLM or LM Studio)
                .apiKey(StringUtils.hasText(apiKey) ? apiKey : "")
                .timeout(Duration.ofMinutes(10))
                .maxRetries(2)
                .build();
        OpenAiChatModel.Builder builder = OpenAiChatModel.builder().options(options);
        if (skipTlsVerification) {
            builder.httpClientBuilderCustomizer(skipTlsCustomizer());
        }
        return builder.build();
    }

    /**
     * Relaxes TLS verification of the underlying OkHttp client of the OpenAI
     * Java SDK for endpoints with self-signed certificates.
     */
    private static OpenAiHttpClientBuilderCustomizer skipTlsCustomizer() {
        return httpClientBuilder -> {
            X509TrustManager trustManager = LlmHttp.trustAllManager();
            SSLContext sslContext = LlmHttp.trustAllSslContext(trustManager);
            httpClientBuilder.sslSocketFactory(sslContext.getSocketFactory()).trustManager(trustManager);
        };
    }
}
