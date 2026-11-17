package net.geant.nmaas.mcp.dto;

import java.util.List;

/**
 * Result of a connection test against a user-provided LLM endpoint.
 * When successful, contains the list of models available on that endpoint.
 */
public record ConnectionTestResult(
        boolean success,
        String message,
        List<String> models) {

    public static ConnectionTestResult success(List<String> models) {
        return new ConnectionTestResult(true, "Connection successful", models);
    }

    public static ConnectionTestResult failure(String message) {
        return new ConnectionTestResult(false, message, List.of());
    }
}
