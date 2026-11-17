package net.geant.nmaas.mcp.dto;

/**
 * Request body for saving (PUT) and testing (POST /test) user LLM configuration.
 * A null or blank apiKey on update means "keep the previously stored key".
 */
public record UserLlmConfigInput(
        String provider,
        String model,
        String baseUrl,
        String apiKey,
        boolean enabled,
        boolean skipTlsVerification) {
}
