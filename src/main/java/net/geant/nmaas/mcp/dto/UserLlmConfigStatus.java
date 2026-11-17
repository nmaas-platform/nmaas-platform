package net.geant.nmaas.mcp.dto;

/**
 * Response of GET /api/v1/chat/config - current state of the user's
 * chat model configuration plus the platform fallback details.
 */
public record UserLlmConfigStatus(
        boolean configured,
        UserLlmConfigView config,
        PlatformModelInfo platformModel) {
}
