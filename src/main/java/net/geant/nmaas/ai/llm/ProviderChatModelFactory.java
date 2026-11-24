package net.geant.nmaas.ai.llm;

import net.geant.nmaas.api.dto.ai.LlmProviderDto;
import net.geant.nmaas.api.dto.mcp.ConnectionTestResultDto;
import org.springframework.ai.chat.model.ChatModel;

/**
 * Strategy for building chat models for a single LLM provider.
 * Implementations must not perform any network calls in
 * {@link #createChatModel(DecryptedLlmConfig)} - all remote interaction
 * belongs to {@link #testConnection(DecryptedLlmConfig)}.
 */
public interface ProviderChatModelFactory {

    LlmProviderDto provider();

    ChatModel createChatModel(DecryptedLlmConfig config);

    ConnectionTestResultDto testConnection(DecryptedLlmConfig config);

}
