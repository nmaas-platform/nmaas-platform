package net.geant.nmaas.mcp.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import net.geant.nmaas.api.dto.mcp.ConnectionTestResult;
import net.geant.nmaas.api.dto.mcp.LlmProvider;
import net.geant.nmaas.api.dto.mcp.ProviderDescriptor;
import net.geant.nmaas.api.dto.mcp.UserLlmConfigInput;
import net.geant.nmaas.api.dto.mcp.UserLlmConfigStatus;
import net.geant.nmaas.api.dto.mcp.UserLlmConfigView;
import net.geant.nmaas.mcp.exception.ChatFeatureDisabledException;
import net.geant.nmaas.mcp.service.ChatFeatureService;
import net.geant.nmaas.mcp.service.UserLlmConfigService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;
import java.util.List;

@RestController
@RequestMapping("/api/${nmaas.api.version:v1}/chat/config")
@Tag(name = "User LLM Configuration", description = "Per-user LLM (chat model) configuration")
public class UserLlmConfigController {

    private final UserLlmConfigService configService;
    private final ChatFeatureService chatFeatureService;

    public UserLlmConfigController(UserLlmConfigService configService,
                                   ChatFeatureService chatFeatureService) {
        this.configService = configService;
        this.chatFeatureService = chatFeatureService;
    }

    @GetMapping
    public UserLlmConfigStatus getStatus() {
        chatFeatureService.assertChatEnabled();
        return configService.getStatus(currentUsername());
    }

    @PutMapping
    public UserLlmConfigView save(@RequestBody UserLlmConfigInput input) {
        chatFeatureService.assertChatEnabled();
        return configService.save(currentUsername(), input);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete() {
        chatFeatureService.assertChatEnabled();
        configService.delete(currentUsername());
    }

    /**
     * Verifies the provided configuration (without saving it) and lists
     * the models available on the endpoint. When no API key is provided
     * in the request, the previously stored key is reused.
     */
    @PostMapping("/test")
    public ConnectionTestResult test(@RequestBody UserLlmConfigInput input) {
        chatFeatureService.assertChatEnabled();
        return configService.testConnection(currentUsername(), input);
    }

    @GetMapping("/providers")
    public List<ProviderDescriptor> providers() {
        chatFeatureService.assertChatEnabled();
        return Arrays.stream(LlmProvider.values())
                .map(ProviderDescriptor::from)
                .toList();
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

    private String currentUsername() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    record ErrorResponse(String message) {
    }
}
