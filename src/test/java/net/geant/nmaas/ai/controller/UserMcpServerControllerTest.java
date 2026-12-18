package net.geant.nmaas.ai.controller;

import net.geant.nmaas.ai.exception.ChatFeatureDisabledException;
import net.geant.nmaas.ai.exception.UserMcpFeatureDisabledException;
import net.geant.nmaas.ai.service.ChatFeatureService;
import net.geant.nmaas.ai.service.UserMcpServerService;
import net.geant.nmaas.api.dto.ai.UserMcpServerInputDto;
import net.geant.nmaas.api.dto.ai.UserMcpServerTestResultDto;
import net.geant.nmaas.api.dto.ai.UserMcpServerDto;
import net.geant.nmaas.api.dto.ai.UserMcpServersStatusDto;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserMcpServerControllerTest {

    private final UserMcpServerService serverService = mock(UserMcpServerService.class);
    private final ChatFeatureService chatFeatureService = mock(ChatFeatureService.class);

    private final UserMcpServerController underTest =
            new UserMcpServerController(serverService, chatFeatureService);

    @BeforeEach
    void setup() {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken("testuser", null));
    }

    @AfterEach
    void cleanup() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldReturnStatus() {
        when(serverService.getStatus("testuser")).thenReturn(new UserMcpServersStatusDto(
                true, 5, 2, List.of()));

        UserMcpServersStatusDto status = underTest.getStatus();

        assertEquals(true, status.featureEnabled());
        assertEquals(5, status.serversLimit());
        assertEquals(2, status.enabledCount());
    }

    @Test
    void shouldCreateServer() {
        UserMcpServerInputDto input = new UserMcpServerInputDto(null, "srv", null, "http://localhost/mcp", null, false, false);
        when(serverService.create(eq("testuser"), any())).thenReturn(
                new UserMcpServerDto(1L, "srv", null, "http://localhost/mcp", false, null, false, false, null));

        UserMcpServerDto view = underTest.create(input);

        assertEquals(1L, view.id());
        assertEquals("srv", view.name());
        verify(chatFeatureService).assertUserMcpEnabled();
    }

    @Test
    void shouldUpdateServer() {
        UserMcpServerInputDto input = new UserMcpServerInputDto(1L, "srv", null, "http://localhost/mcp", null, true, false);
        when(serverService.update(eq("testuser"), eq(1L), any())).thenReturn(
                new UserMcpServerDto(1L, "srv", null, "http://localhost/mcp", false, null, true, false, null));

        UserMcpServerDto view = underTest.update(1L, input);

        assertTrue(view.enabled());
        verify(serverService).update(eq("testuser"), eq(1L), any());
    }

    @Test
    void shouldDeleteServer() {
        underTest.delete(1L);

        verify(serverService).delete("testuser", 1L);
    }

    @Test
    void shouldTestServer() {
        UserMcpServerInputDto input = new UserMcpServerInputDto(1L, "srv", null, "http://localhost/mcp", null, false, false);
        when(serverService.testConnection(eq("testuser"), any()))
                .thenReturn(UserMcpServerTestResultDto.success(List.of("echo")));

        UserMcpServerTestResultDto result = underTest.test(input);

        assertEquals(true, result.success());
        assertEquals(List.of("echo"), result.tools());
    }

    @Test
    void shouldPropagateChatDisabled() {
        doThrow(new ChatFeatureDisabledException("Chat feature is disabled"))
                .when(chatFeatureService).assertChatEnabled();

        assertThrows(ChatFeatureDisabledException.class, underTest::getStatus);
    }

    @Test
    void shouldPropagateUserMcpDisabled() {
        doThrow(new UserMcpFeatureDisabledException("User MCP servers feature is disabled"))
                .when(chatFeatureService).assertUserMcpEnabled();

        UserMcpServerInputDto input = new UserMcpServerInputDto(null, "srv", null, "http://localhost/mcp", null, false, false);
        assertThrows(UserMcpFeatureDisabledException.class, () -> underTest.create(input));
    }

    @Test
    void shouldMapValidationErrorsToBadRequest() {
        ResponseEntity<UserMcpServerController.ErrorResponse> response =
                underTest.handleValidation(new IllegalArgumentException("URL must not be empty"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("URL must not be empty", response.getBody().message());
    }

    @Test
    void shouldMapFeatureDisabledToNotFound() {
        ResponseEntity<UserMcpServerController.ErrorResponse> response =
                underTest.handleUserMcpFeatureDisabled(new UserMcpFeatureDisabledException("disabled"));

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }
}
