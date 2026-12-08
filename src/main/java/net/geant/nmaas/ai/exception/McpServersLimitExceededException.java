package net.geant.nmaas.ai.exception;

/**
 * Thrown when the user has more MCP servers enabled than the current
 * platform-wide limit allows (e.g. after an administrator lowered it).
 * The chat stays unavailable until the user disables enough servers.
 */
public class McpServersLimitExceededException extends RuntimeException {

    public McpServersLimitExceededException(String message) {
        super(message);
    }
}
