package net.geant.nmaas.mcp.llm;

import lombok.Getter;

import java.util.List;

/**
 * LLM providers supported by the per-user chat configuration.
 * Each entry describes the fields required from the user so that
 * the portal can render a dynamic configuration form.
 */
@Getter
public enum LlmProvider {

    OLLAMA(
            "Ollama",
            null,
            true,
            false,
            List.of(
                    new ProviderField("baseUrl", "Base URL", true, false, "http://localhost:11434"),
                    new ProviderField("model", "Model", true, false, "qwen3.8:27b"),
                    new ProviderField("apiKey", "API key (optional, for gated endpoints)", false, true, null),
                    new ProviderField("skipTlsVerification", "Skip TLS certificate verification (self-signed certificates)", false, false, null)
            )),

    OPENAI(
            "OpenAI-compatible",
            "https://api.openai.com/v1",
            false,
            true,
            List.of(
                    new ProviderField("baseUrl", "Base URL (optional, defaults to https://api.openai.com/v1)", false, false, "https://api.openai.com/v1"),
                    new ProviderField("model", "Model", true, false, "gpt-4o-mini"),
                    new ProviderField("apiKey", "API key", true, true, "sk-..."),
                    new ProviderField("skipTlsVerification", "Skip TLS certificate verification (self-signed certificates)", false, false, null)
            ));

    private final String label;
    private final String defaultBaseUrl;
    private final boolean requiresBaseUrl;
    private final boolean requiresApiKey;
    private final List<ProviderField> fields;

    LlmProvider(String label,
                String defaultBaseUrl,
                boolean requiresBaseUrl,
                boolean requiresApiKey,
                List<ProviderField> fields) {
        this.label = label;
        this.defaultBaseUrl = defaultBaseUrl;
        this.requiresBaseUrl = requiresBaseUrl;
        this.requiresApiKey = requiresApiKey;
        this.fields = fields;
    }

    public record ProviderField(String name, String label, boolean required, boolean secret, String placeholder) {
    }
}
