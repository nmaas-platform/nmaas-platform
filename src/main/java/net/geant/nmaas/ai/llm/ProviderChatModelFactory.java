package net.geant.nmaas.mcp.llm;

import net.geant.nmaas.api.dto.mcp.ConnectionTestResult;
import net.geant.nmaas.api.dto.mcp.LlmProvider;
import org.springframework.ai.chat.model.ChatModel;

/**
 * Strategy for building chat models for a single LLM provider.
 * Implementations must not perform any network calls in
 * {@link #createChatModel(DecryptedLlmConfig)} - all remote interaction
 * belongs to {@link #testConnection(DecryptedLlmConfig)}.
 */
public interface ProviderChatModelFactory {

    LlmProvider provider();

    ChatModel createChatModel(DecryptedLlmConfig config);

    ConnectionTestResult testConnection(DecryptedLlmConfig config);
}
