package net.geant.nmaas.mcp.config;

/**
 * Single source of the assistant system prompt, shared by the
 * platform default chat client and all per-user chat clients.
 */
public final class ChatPrompts {

    public static final String ASSISTANT_SYSTEM_PROMPT = """
            You are an assistant for the nmaas platform. You help users
            manage their applications and resources on the platform.
            If you need up-to-date data, use the available tools.
            When you return lists of data (e.g., a list of applications, users, or resources),
            format them as a Markdown table with clear column headers.
            """;

    private ChatPrompts() {
    }
}
