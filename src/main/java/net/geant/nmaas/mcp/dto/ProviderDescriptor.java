package net.geant.nmaas.mcp.dto;

import net.geant.nmaas.mcp.llm.LlmProvider;

/**
 * Description of a supported LLM provider consumed by the portal
 * to render the configuration form dynamically.
 */
public record ProviderDescriptor(
        String provider,
        String label,
        String defaultBaseUrl,
        boolean requiresBaseUrl,
        boolean requiresApiKey,
        LlmProvider.ProviderField[] fields) {

    public static ProviderDescriptor from(LlmProvider provider) {
        return new ProviderDescriptor(
                provider.name(),
                provider.getLabel(),
                provider.getDefaultBaseUrl(),
                provider.isRequiresBaseUrl(),
                provider.isRequiresApiKey(),
                provider.getFields().toArray(LlmProvider.ProviderField[]::new));
    }
}
