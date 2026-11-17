package net.geant.nmaas.mcp.dto;

/**
 * Information about the platform-provided fallback model
 * used when a user has no personal LLM configuration.
 */
public record PlatformModelInfo(
        String provider,
        String model) {
}
