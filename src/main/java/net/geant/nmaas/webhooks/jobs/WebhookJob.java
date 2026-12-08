package net.geant.nmaas.webhooks.jobs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.api.dto.webhooks.WebhookEventDto;
import net.geant.nmaas.notifications.MailAttributes;
import net.geant.nmaas.notifications.NotificationEvent;
import net.geant.nmaas.notifications.templates.MailType;
import net.geant.nmaas.orchestration.exceptions.WebServiceCommunicationException;
import net.geant.nmaas.portal.service.AutoWebhookTemplateService;
import net.geant.nmaas.portal.service.WebhookHistoryService;
import net.geant.nmaas.portal.service.impl.WebhookEventService;
import org.modelmapper.ModelMapper;
import org.quartz.Job;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.Map;

@RequiredArgsConstructor
@Slf4j
public abstract class WebhookJob implements Job {

    private static final String AUTHORIZATION_HEADER = "Authorization";

    protected final RestClient restClient;
    protected final WebhookEventService webhookEventService;
    protected final ModelMapper modelMapper;
    protected final WebhookHistoryService webhookHistoryService;
    protected final AutoWebhookTemplateService templateService;
    protected final ApplicationEventPublisher eventPublisher;

    protected void callWebhook(WebhookEventDto webhook, Object payload) {
        // throw WebServiceCommunicationException for any possible error in calling webhook
        String requestBody = "";
        try {
            requestBody = templateService.render(webhook.getTemplate(), payload);
            RestClient.RequestBodySpec request = restClient.post()
                    .uri(webhook.getTargetUrl())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(requestBody);

            if (AUTHORIZATION_HEADER.equals(webhook.getAuthorizationHeader())) {
                request.header(AUTHORIZATION_HEADER, "Bearer " + webhook.getTokenValue());
            } else if (webhook.getAuthorizationHeader() != null) {
                request.header(webhook.getAuthorizationHeader(), webhook.getTokenValue());
            }

            ResponseEntity<String> response = request
                    .retrieve()
                    .toEntity(String.class);

            String body = response.getBody();
            webhookHistoryService.create(webhook, payload, response.getStatusCode().value(), body, requestBody);

            if (!response.getStatusCode().is2xxSuccessful()) {
                String errorMessage = "Webhook call failed with status: " + response.getStatusCode().value() + ", body: " + body;
                log.error(errorMessage);
                throw new WebServiceCommunicationException(errorMessage, response.getStatusCode().value(), response.getBody());
            }
            log.info("Webhook call for {} was successful. Response: {}", webhook.getEventType(), body);

        } catch (Exception e) {
            log.error("Webhook call failed: {}", e.getMessage(), e);
            if (e instanceof WebServiceCommunicationException we) {
                webhookHistoryService.create(webhook, payload, we.getResponseStatus(), we.getResponseBody(), requestBody);
            } else if (e instanceof HttpClientErrorException he) {
                webhookHistoryService.create(webhook, payload, he.getStatusCode().value(), he.getResponseBodyAsString(), requestBody);
            } else {
                webhookHistoryService.create(webhook, payload, null, null, requestBody);
            }
            
            // Send failure notification if enabled and creator exists
            if (Boolean.TRUE.equals(webhook.getNotifyOnFailure()) && webhook.getCreatedBy() != null) {
                sendFailureNotification(webhook, e);
            }
            
            throw new WebServiceCommunicationException("Webhook call failed: " + e.getMessage());
        }
    }

    private void sendFailureNotification(WebhookEventDto webhook, Exception error) {
        try {
            Map<String, Object> attributes = new HashMap<>();
            attributes.put("webhookName", webhook.getName());
            attributes.put("webhookEventType", webhook.getEventType().name());
            attributes.put("targetUrl", webhook.getTargetUrl());
            attributes.put("errorMessage", error.getMessage());
            attributes.put("creatorUsername", webhook.getCreatedBy().getUsername());
            
            MailAttributes mailAttributes = MailAttributes.builder()
                    .mailType(MailType.WEBHOOK_EXECUTION_FAILED)
                    .otherAttributes(attributes)
                    .build();
            
            eventPublisher.publishEvent(new NotificationEvent(this, mailAttributes));
            log.info("Sent webhook failure notification for webhook '{}' to creator '{}'", 
                     webhook.getName(), webhook.getCreatedBy().getUsername());
        } catch (Exception e) {
            log.error("Failed to send webhook failure notification: {}", e.getMessage(), e);
        }
    }

}
