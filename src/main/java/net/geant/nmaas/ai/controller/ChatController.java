package net.geant.nmaas.mcp.controller;

import net.geant.nmaas.mcp.exception.ChatFeatureDisabledException;
import net.geant.nmaas.mcp.exception.NoChatModelConfiguredException;
import net.geant.nmaas.mcp.exception.TokenLimitExceeded;
import net.geant.nmaas.mcp.service.ChatFeatureService;
import net.geant.nmaas.mcp.service.ChatService;
import net.geant.nmaas.mcp.service.TokenLimitService;
import net.geant.nmaas.mcp.service.UserLlmConfigService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/${nmaas.api.version:v1}/chat")
public class ChatController {

    private final ChatService chatService;
    private final TokenLimitService tokenLimitService;
    private final UserLlmConfigService userLlmConfigService;
    private final ChatFeatureService chatFeatureService;

    public ChatController(ChatService chatService,
                          TokenLimitService tokenLimitService,
                          UserLlmConfigService userLlmConfigService,
                          ChatFeatureService chatFeatureService) {
        this.chatService = chatService;
        this.tokenLimitService = tokenLimitService;
        this.userLlmConfigService = userLlmConfigService;
        this.chatFeatureService = chatFeatureService;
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

        var result = chatService.reply(username, request.message());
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

    @ExceptionHandler(TokenLimitExceeded.class)
    public ResponseEntity<ErrorResponse> handleTokenLimit(TokenLimitExceeded ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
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

    record ErrorResponse(String message) {
    }
}
