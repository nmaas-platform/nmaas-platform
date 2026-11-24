package net.geant.nmaas.ai.config;

import io.modelcontextprotocol.client.transport.customizer.McpSyncHttpClientRequestCustomizer;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Configuration
public class McpAuthConfig {

    @Bean
    McpSyncHttpClientRequestCustomizer requestCustomizer() {
        return (builder, method, endpoint, body, context) -> {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                String authHeader = attrs.getRequest().getHeader("Authorization");
                if (authHeader != null) {
                    builder.header("Authorization", authHeader);
                }
            }
        };
    }

    /**
     * Fallback used when the MCP client is disabled entirely
     * (spring.ai.mcp.client.enabled=false, for deployments without the
     * MCP server): the assistant then runs without platform tools.
     */
    @Bean
    @ConditionalOnProperty(prefix = "spring.ai.mcp.client", name = "enabled", havingValue = "false")
    ToolCallbackProvider emptyToolCallbackProvider() {
        return ToolCallbackProvider.from();
    }
}
