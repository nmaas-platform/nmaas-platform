package net.geant.nmaas.mcp.llm;

import net.geant.nmaas.api.dto.mcp.LlmProvider;

/**
 * Decrypted, ready-to-use view of a user's LLM configuration.
 * Secrets are only present in this in-memory representation.
 */
public record DecryptedLlmConfig(
        LlmProvider provider,
        String model,
        String baseUrl,
        String apiKey,
        boolean skipTlsVerification) {

    public DecryptedLlmConfig {
        provider = provider == null ? LlmProvider.OPENAI : provider;
    }
}
