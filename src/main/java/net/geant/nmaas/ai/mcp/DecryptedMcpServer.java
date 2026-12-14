package net.geant.nmaas.ai.mcp;

/**
 * Decrypted form of a stored user MCP server, used to build MCP clients.
 * The plain token exists only in memory and is never logged.
 */
public record DecryptedMcpServer(
        Long id,
        Long userId,
        String name,
        String url,
        String authToken,
        boolean skipTlsVerification) {
}
