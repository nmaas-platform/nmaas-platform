//package net.geant.nmaas.mcp;
//
//import io.modelcontextprotocol.client.McpClient;
//import io.modelcontextprotocol.client.McpSyncClient;
//import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
//import org.springframework.beans.factory.annotation.Value;
//import org.springframework.context.annotation.Bean;
//import org.springframework.context.annotation.Configuration;
//
//@Configuration
//public class McpClientConfig {
//
//    @Bean
//    McpSyncClient mcpSyncClient(@Value("${nmaas.mcp.server-url}") String mcpServerUrl) {
//        HttpClientStreamableHttpTransport transport = HttpClientStreamableHttpTransport.builder(mcpServerUrl).build();
//        McpSyncClient client = McpClient.sync(transport).build();
//        client.initialize();
//        return client;
//    }
//}