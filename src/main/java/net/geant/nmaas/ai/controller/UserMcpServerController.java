package net.geant.nmaas.ai.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import net.geant.nmaas.ai.exception.ChatFeatureDisabledException;
import net.geant.nmaas.ai.exception.UserMcpFeatureDisabledException;
import net.geant.nmaas.ai.service.ChatFeatureService;
import net.geant.nmaas.ai.service.UserMcpServerService;
import net.geant.nmaas.api.dto.ai.UserMcpServerInputDto;
import net.geant.nmaas.api.dto.ai.UserMcpServerTestResultDto;
import net.geant.nmaas.api.dto.ai.UserMcpServerViewDto;
import net.geant.nmaas.api.dto.ai.UserMcpServersStatusDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/${nmaas.api.version:v1}/chat/mcp-servers")
@Tag(name = "User MCP Servers", description = "Per-user MCP servers attached to the chat assistant")
public class UserMcpServerController {

    private final UserMcpServerService serverService;
    private final ChatFeatureService chatFeatureService;

    public UserMcpServerController(UserMcpServerService serverService,
                                   ChatFeatureService chatFeatureService) {
        this.serverService = serverService;
        this.chatFeatureService = chatFeatureService;
    }

    @GetMapping
    public UserMcpServersStatusDto getStatus() {
        chatFeatureService.assertChatEnabled();
        return serverService.getStatus(currentUsername());
    }

    @PostMapping
    public UserMcpServerViewDto create(@RequestBody UserMcpServerInputDto input) {
        chatFeatureService.assertChatEnabled();
        chatFeatureService.assertUserMcpEnabled();
        return serverService.create(currentUsername(), input);
    }

    @PutMapping("/{id}")
    public UserMcpServerViewDto update(@PathVariable Long id, @RequestBody UserMcpServerInputDto input) {
        chatFeatureService.assertChatEnabled();
        chatFeatureService.assertUserMcpEnabled();
        return serverService.update(currentUsername(), id, input);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        chatFeatureService.assertChatEnabled();
        chatFeatureService.assertUserMcpEnabled();
        serverService.delete(currentUsername(), id);
    }

    /**
     * Verifies the provided server (without saving it) and lists the tools
     * it exposes. When no token is provided and the input carries the id of
     * a saved server, the stored token is reused.
     */
    @PostMapping("/test")
    public UserMcpServerTestResultDto test(@RequestBody UserMcpServerInputDto input) {
        chatFeatureService.assertChatEnabled();
        chatFeatureService.assertUserMcpEnabled();
        return serverService.testConnection(currentUsername(), input);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ErrorResponse> handleValidation(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse(ex.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<ErrorResponse> handleInternalState(IllegalStateException ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse(ex.getMessage()));
    }

    @ExceptionHandler(ChatFeatureDisabledException.class)
    public ResponseEntity<ErrorResponse> handleChatFeatureDisabled(ChatFeatureDisabledException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse(ex.getMessage()));
    }

    @ExceptionHandler(UserMcpFeatureDisabledException.class)
    public ResponseEntity<ErrorResponse> handleUserMcpFeatureDisabled(UserMcpFeatureDisabledException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse(ex.getMessage()));
    }

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    record ErrorResponse(String message) {
    }
}
