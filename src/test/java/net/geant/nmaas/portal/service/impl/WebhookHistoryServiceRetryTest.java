package net.geant.nmaas.portal.service.impl;

import net.geant.nmaas.api.dto.webhooks.WebhookEventDto;
import net.geant.nmaas.api.dto.webhooks.WebhookEventTypeDto;
import net.geant.nmaas.orchestration.exceptions.WebServiceCommunicationException;
import net.geant.nmaas.portal.api.exceptions.MissingElementException;
import net.geant.nmaas.portal.domain.converters.WebhookHistoryConverter;
import net.geant.nmaas.portal.persistence.entity.WebhookEventType;
import net.geant.nmaas.portal.persistence.entity.WebhookHistory;
import net.geant.nmaas.portal.persistence.repositories.DomainRepository;
import net.geant.nmaas.portal.persistence.repositories.WebhookHistoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebhookHistoryServiceRetryTest {

    private static final long HISTORY_ID = 1L;
    private static final long WEBHOOK_ID = 10L;

    private final WebhookHistoryRepository webhookHistoryRepository = mock(WebhookHistoryRepository.class);
    private final DomainRepository domainRepository = mock(DomainRepository.class);
    private final WebhookEventService webhookEventService = mock(WebhookEventService.class);
    private final RestClient restClient = mock(RestClient.class);
    private final ModelMapper modelMapper = new ModelMapper();
    private final JsonMapper jsonMapper = new JsonMapper();
    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-12-21T10:00:00Z"), ZoneId.of("UTC"));

    private WebhookHistoryServiceImpl service;

    private final RestClient.RequestBodyUriSpec requestUriSpec = mock(RestClient.RequestBodyUriSpec.class);
    private final RestClient.RequestBodySpec requestBodySpec = mock(RestClient.RequestBodySpec.class);
    private final RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);

    @BeforeEach
    void setup() {
        modelMapper.addConverter(new WebhookHistoryConverter());
        service = new WebhookHistoryServiceImpl(
                webhookHistoryRepository, domainRepository, modelMapper, jsonMapper, fixedClock, webhookEventService, restClient);

        WebhookHistory history = new WebhookHistory();
        history.setId(HISTORY_ID);
        history.setWebhookEventId(WEBHOOK_ID);
        history.setEventType(WebhookEventType.APPLICATION_DEPLOYMENT);
        history.setUrl("https://example.com/webhook");
        history.setRequestBody("{\"deployment\": 123}");
        when(webhookHistoryRepository.findById(HISTORY_ID)).thenReturn(Optional.of(history));

        when(webhookHistoryRepository.save(any(WebhookHistory.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void stubWebhook(String authorizationHeader) {
        WebhookEventDto webhook = new WebhookEventDto(WEBHOOK_ID, "webhook", "https://example.com/webhook", WebhookEventTypeDto.APPLICATION_DEPLOYMENT);
        webhook.setAuthorizationHeader(authorizationHeader);
        webhook.setTokenValue("token");
        try {
            when(webhookEventService.getById(WEBHOOK_ID)).thenReturn(webhook);
        } catch (java.security.GeneralSecurityException _) {
        }
    }

    private void stubRestCall(int status, String body) {
        when(restClient.post()).thenReturn(requestUriSpec);
        when(requestUriSpec.uri(anyString())).thenReturn(requestBodySpec);
        when(requestBodySpec.contentType(any(MediaType.class))).thenReturn(requestBodySpec);
        when(requestBodySpec.body(anyString())).thenReturn(requestBodySpec);
        when(requestBodySpec.header(anyString(), anyString())).thenReturn(requestBodySpec);
        when(requestBodySpec.retrieve()).thenReturn(responseSpec);
        when(responseSpec.toEntity(String.class)).thenReturn(ResponseEntity.status(status)
                .headers(new HttpHeaders())
                .body(body));
    }

    @Test
    void shouldRetrySuccessfullyAndRecordHistory() {
        stubWebhook(null);
        stubRestCall(200, "ok");

        service.retry(HISTORY_ID);

        verify(webhookHistoryRepository).save(any(WebhookHistory.class));
    }

    @Test
    void shouldThrowOnNon2xxResponse() {
        stubWebhook(null);
        stubRestCall(500, "error");

        WebServiceCommunicationException exception = assertThrows(WebServiceCommunicationException.class, () -> service.retry(HISTORY_ID));
        assertEquals(500, exception.getResponseStatus());
        verify(webhookHistoryRepository).save(any(WebhookHistory.class));
    }

    @Test
    void shouldThrowWhenHistoryNotFound() {
        when(webhookHistoryRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(MissingElementException.class, () -> service.retry(999L));
    }

    @Test
    void shouldThrowWhenWebhookDeleted() {
        try {
            when(webhookEventService.getById(WEBHOOK_ID)).thenThrow(new MissingElementException("not found"));
        } catch (java.security.GeneralSecurityException _) {
        }

        assertThrows(MissingElementException.class, () -> service.retry(HISTORY_ID));
    }

}
