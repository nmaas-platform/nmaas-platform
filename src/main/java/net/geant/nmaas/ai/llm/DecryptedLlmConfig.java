package net.geant.nmaas.ai.llm;

import net.geant.nmaas.api.dto.ai.LlmProviderDto;

/**
 * Decrypted, ready-to-use view of a user's LLM configuration.
 * Secrets are only present in this in-memory representation.
 */
public record DecryptedLlmConfig(
        LlmProviderDto provider,
        String model,
        String baseUrl,
        String apiKey,
        boolean skipTlsVerification) {

    public DecryptedLlmConfig {
        provider = provider == null ? LlmProviderDto.OPENAI : provider;
    }
}
