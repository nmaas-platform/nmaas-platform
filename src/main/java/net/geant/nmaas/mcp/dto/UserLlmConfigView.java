package net.geant.nmaas.mcp.dto;

/**
 * Masked view of a stored user LLM configuration. Never contains the plain API key.
 */
public record UserLlmConfigView(
        String provider,
        String model,
        String baseUrl,
        boolean hasApiKey,
        String apiKeyMasked,
        boolean enabled,
        boolean skipTlsVerification,
        String updatedAt) {
}
