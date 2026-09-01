package net.geant.nmaas.mcp.controller;

import net.geant.nmaas.mcp.exception.TokenLimitExceeded;
import net.geant.nmaas.mcp.model.ChatReply;
import net.geant.nmaas.mcp.service.ChatService;
import net.geant.nmaas.mcp.service.TokenLimitService;
import net.geant.nmaas.portal.persistence.entity.User;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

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
        String username = currentUserUsername();

        tokenLimitService.checkLimit(username);

        ChatReply result = chatService.reply(request.message());

        tokenLimitService.recordUsage(username, result.totalTokens());

        return new ChatResponse(result.text());
    }

    @ExceptionHandler(TokenLimitExceeded.class)
    public ResponseEntity<ErrorResponse> handleTokenLimit(TokenLimitExceeded ex) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .body(new ErrorResponse(ex.getMessage()));
    }

    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assert auth != null;
        User user = (User) auth.getPrincipal();
        assert user != null;
        return user.getId();
    }
    private String currentUserUsername() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        assert auth != null;
        return Objects.requireNonNull(auth.getPrincipal()).toString();
    }

    public record ChatRequest(String message) {}
    public record ChatResponse(String reply) {}
    public record ErrorResponse(String message) {}
}