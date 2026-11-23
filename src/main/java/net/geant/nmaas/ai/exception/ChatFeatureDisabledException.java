package net.geant.nmaas.mcp.exception;

/**
 * Thrown when the chat feature is switched off platform-wide
 * (portal.config.chatEnabled=false, changeable at runtime by a system
 * admin in the portal configuration panel).
 */
public class ChatFeatureDisabledException extends RuntimeException {

    public ChatFeatureDisabledException(String message) {
        super(message);
    }
}
