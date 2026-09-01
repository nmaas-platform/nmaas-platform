package net.geant.nmaas.mcp.service;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.mcp.model.ChatReply;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.stereotype.Service;


@Service
@Slf4j
public class ChatService {

    private final ChatClient chatClient;

    public ChatService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    //    public String reply(String userMessage) {
//        return chatClient.prompt(userMessage)
//                .call()
//                .content();
//    }
    public ChatReply reply(String userMessage) {
        ChatResponse response = chatClient.prompt(userMessage).call().chatResponse();
        assert response != null;
        Usage usage = response.getMetadata().getUsage();
        log.info("Prompt: {}, Completion: {}, Total: {}",
                usage.getPromptTokens(), usage.getCompletionTokens(), usage.getTotalTokens());
        String text = response.getResult().getOutput().getText();
        return new ChatReply(text, usage.getTotalTokens());
    }
}

//@Service
//public class MockChatService {
//
//
//    private final McpSyncClient mcpClient;
//
//    public MockChatService(List<McpSyncClient> mcpClients) {
//        this.mcpClient = mcpClients.getFirst();
//    }
//
//    public String reply(String userMessage) {
//        var tools = mcpClient.listTools().tools();
//
//        var matchedTool = tools.stream()
//                .filter(tool -> userMessage.toLowerCase().contains(tool.name().toLowerCase()))
//                .findFirst();
//
//        if (matchedTool.isPresent()) {
//            var tool = matchedTool.get();
//            var result = mcpClient.callTool(new McpSchema.CallToolRequest(tool.name(), Map.of("searchValue", "Test")));
//            return "I called the tool '" + tool.name() + "'. Result: " + result.content();
//        }
//
//        return "This is a mock response. I couldn't find a suitable tool for the message: \"" + userMessage + "\"";
//    }
//}