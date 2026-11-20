package net.geant.nmaas.mcp.exception;

/**
 * Thrown when a chat request cannot be served because the user has no
 * personal LLM configuration and the platform-provided fallback model
 * is disabled (spring.ai.model.chat=none, i.e. no 'chat' profile).
 */
public class NoChatModelConfiguredException extends RuntimeException {

    public NoChatModelConfiguredException(String message) {
        super(message);
    }
}
