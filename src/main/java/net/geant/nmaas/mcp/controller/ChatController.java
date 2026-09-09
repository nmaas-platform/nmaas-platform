package net.geant.nmaas.mcp.controller;

import net.geant.nmaas.mcp.exception.TokenLimitExceeded;
import net.geant.nmaas.mcp.service.ChatService;
import net.geant.nmaas.mcp.service.TokenLimitService;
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

    public ChatController(ChatService chatService, TokenLimitService tokenLimitService) {
        this.chatService = chatService;
        this.tokenLimitService = tokenLimitService;
    }

    @PostMapping
    public ChatResponse chat(@RequestBody ChatRequest request) throws TokenLimitExceeded {
        String username = currentUsername();

        tokenLimitService.checkLimit(username);

        var result = chatService.reply(request.message());
        long dailyTotal = tokenLimitService.recordUsage(username, result.totalTokens());

        return new ChatResponse(result.text(), dailyTotal, TokenLimitService.getDailyLimit());
    }

    @GetMapping("/usage")
    public UsageResponse usage() {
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