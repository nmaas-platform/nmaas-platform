package net.geant.nmaas.ai.service;

/**
 * Published whenever a user's MCP server is created, updated or deleted.
 * Listeners (e.g. the MCP client cache) use it to invalidate stale state.
 */
public record UserMcpServersChangedEvent(Long userId, Long serverId) {
}
