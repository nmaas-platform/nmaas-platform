package net.geant.nmaas.ai.controller;

import net.geant.nmaas.ai.exception.ChatFeatureDisabledException;
import net.geant.nmaas.ai.exception.McpServersLimitExceededException;
import net.geant.nmaas.ai.exception.NoChatModelConfiguredException;
import net.geant.nmaas.ai.exception.TokenLimitExceeded;
import net.geant.nmaas.ai.service.ChatFeatureService;
import net.geant.nmaas.ai.service.ChatHistoryService;
import net.geant.nmaas.ai.service.ChatService;
import net.geant.nmaas.ai.service.TokenLimitService;
import net.geant.nmaas.ai.service.UserLlmConfigService;
import net.geant.nmaas.ai.service.UserMcpServerService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/${nmaas.api.version:v1}/chat")
public class ChatController {

    private final ChatService chatService;
    private final TokenLimitService tokenLimitService;
    private final UserLlmConfigService userLlmConfigService;
    private final ChatFeatureService chatFeatureService;
    private final ChatHistoryService chatHistoryService;
    private final UserMcpServerService userMcpServerService;

    public ChatController(ChatService chatService,
                          TokenLimitService tokenLimitService,
                          UserLlmConfigService userLlmConfigService,
                          ChatFeatureService chatFeatureService,
                          ChatHistoryService chatHistoryService,
                          UserMcpServerService userMcpServerService) {
        this.chatService = chatService;
        this.tokenLimitService = tokenLimitService;
        this.userLlmConfigService = userLlmConfigService;
        this.chatFeatureService = chatFeatureService;
        this.chatHistoryService = chatHistoryService;
        this.userMcpServerService = userMcpServerService;
    }

    @PostMapping
    public ChatResponse chat(@RequestBody ChatRequest request) throws TokenLimitExceeded {
        chatFeatureService.assertChatEnabled();
        String username = currentUsername();

        // the daily token limit protects the platform-provided (fallback) model only;
        // users who bring their own model are not limited, usage is still recorded
        boolean usingOwnModel = userLlmConfigService.hasEnabledConfig(username);
        if (!usingOwnModel) {
            tokenLimitService.checkLimit(username);
        }

        // the number of enabled MCP servers must stay within the current
        // platform-wide limit (an administrator may have lowered it)
        userMcpServerService.assertEnabledWithinLimit(username);

        // context first (without the new message), then persist the user message
        // so it survives a failed model call, and finally the assistant reply
        var conversationContext = chatHistoryService.getConversationContext(username);
        chatHistoryService.saveUserMessage(username, request.message());
        var result = chatService.reply(username, request.message(), conversationContext);
        chatHistoryService.saveAssistantMessage(username, result.text());
        long dailyTotal = tokenLimitService.recordUsage(username, result.totalTokens());

        return new ChatResponse(result.text(), dailyTotal, TokenLimitService.getDailyLimit());
    }

    @GetMapping("/usage")
    public UsageResponse usage() {
        chatFeatureService.assertChatEnabled();
        String username = currentUsername();
        return new UsageResponse(
                tokenLimitService.getCurrentUsage(username),
                TokenLimitService.getDailyLimit()
        );
    }

    @GetMapping("/history")
    public HistoryResponse history() {
        chatFeatureService.assertChatEnabled();
        String username = currentUsername();
        List<HistoryEntry> messages = chatHistoryService.getHistory(username).stream()
                .map(message -> new HistoryEntry(
                        message.getRole().name(),
                        message.getContent(),
                        message.getCreatedAt()))
                .toList();
        return new HistoryResponse(messages);
    }

    @DeleteMapping("/history")
    public ResponseEntity<Void> clearHistory() {
        chatFeatureService.assertChatEnabled();
        chatHistoryService.clearHistory(currentUsername());
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(TokenLimitExceeded.class)
    public ResponseEntity<ErrorResponse> handleTokenLimit(TokenLimitExceeded ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(new ErrorResponse(ex.getMessage()));
    }

    @ExceptionHandler(McpServersLimitExceededException.class)
    public ResponseEntity<ErrorResponse> handleMcpServersLimit(McpServersLimitExceededException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponse(ex.getMessage()));
    }

    @ExceptionHandler(NoChatModelConfiguredException.class)
    public ResponseEntity<ErrorResponse> handleNoChatModelConfigured(NoChatModelConfiguredException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ErrorResponse(ex.getMessage()));
    }

    @ExceptionHandler(ChatFeatureDisabledException.class)
    public ResponseEntity<ErrorResponse> handleChatFeatureDisabled(ChatFeatureDisabledException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse(ex.getMessage()));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    record ChatRequest(String message) {
    }

    record ChatResponse(String reply, long dailyTotal, long dailyLimit) {
    }

    record UsageResponse(long dailyTotal, long dailyLimit) {
    }

    record HistoryResponse(List<HistoryEntry> messages) {
    }

    record HistoryEntry(String role, String content, LocalDateTime createdAt) {
    }

    record ErrorResponse(String message) {
    }
}
