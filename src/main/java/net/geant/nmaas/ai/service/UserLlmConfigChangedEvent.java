package net.geant.nmaas.mcp.service;

/**
 * Published whenever a user's LLM configuration is created, updated or deleted.
 * Listeners (e.g. the chat client cache) use it to invalidate stale state.
 */
public record UserLlmConfigChangedEvent(Long userId) {
}
