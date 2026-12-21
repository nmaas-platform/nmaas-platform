package net.geant.nmaas.portal.api.webhooks;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import net.geant.nmaas.api.dto.webhooks.WebhookHistoryDto;
import net.geant.nmaas.orchestration.exceptions.WebServiceCommunicationException;
import net.geant.nmaas.portal.persistence.entity.WebhookEventType;
import net.geant.nmaas.portal.service.WebhookHistoryService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/${nmaas.api.version:v1}/webhooks-history")
@RequiredArgsConstructor
@Tag(name = "Webhook History", description = "Webhook history management API")
public class WebhookHistoryController {

    private final WebhookHistoryService webhookHistoryService;

    @GetMapping("/{id}")
    @Transactional
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN') || hasRole('ROLE_OPERATOR') || hasRole('ROLE_DOMAIN_ADMIN')")
    public ResponseEntity<WebhookHistoryDto> getWebhookHistory(@PathVariable Long id) {
        return ResponseEntity.ok(webhookHistoryService.getById(id));
    }

    @PostMapping("/{id}/retry")
    @Transactional
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN') || hasRole('ROLE_OPERATOR')")
    @Operation(summary = "Re-attempt delivery of a webhook call recorded in the given history entry")
    public ResponseEntity<WebhookHistoryDto> retryWebhookHistory(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(webhookHistoryService.retry(id));
        } catch (WebServiceCommunicationException e) {
            return ResponseEntity.status(e.getResponseStatus() > 0
                            ? HttpStatus.valueOf(e.getResponseStatus())
                            : HttpStatus.BAD_GATEWAY)
                    .header("X-Webhook-History-Id", String.valueOf(e.getWebhookHistoryId()))
                    .build();
        }
    }

    @GetMapping
    @Transactional
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN') || hasRole('ROLE_OPERATOR')")
    public ResponseEntity<List<WebhookHistoryDto>> search(
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) WebhookEventType eventType,
            @RequestParam(required = false) String domainCodename,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to
    ) {
        return ResponseEntity.ok(webhookHistoryService.search(eventId, eventType, domainCodename, from, to));
    }

    @GetMapping(params = "page")
    @Transactional
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN') || hasRole('ROLE_OPERATOR')")
    public Page<WebhookHistoryDto> search(
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) WebhookEventType eventType,
            @RequestParam(required = false) String domainCodename,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            Pageable pageable
    ) {
        return webhookHistoryService.search(eventId, eventType, domainCodename, from, to, pageable);
    }

    @GetMapping("/domain/{domainId}")
    @Transactional
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN') || hasRole('ROLE_OPERATOR') || hasPermission(#domainId, 'domain', 'OWNER')")
    public ResponseEntity<List<WebhookHistoryDto>> searchInDomain(
            @PathVariable Long domainId,
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) WebhookEventType eventType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return ResponseEntity.ok(webhookHistoryService.search(eventId, eventType, domainId, from, to));
    }

    @GetMapping("/domain/{domainId}/page")
    @Transactional
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN') || hasRole('ROLE_OPERATOR') || hasPermission(#domainId, 'domain', 'OWNER')")
    public Page<WebhookHistoryDto> searchInDomain(
            @PathVariable Long domainId,
            @RequestParam(required = false) Long eventId,
            @RequestParam(required = false) WebhookEventType eventType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            Pageable pageable
    ) {
        return webhookHistoryService.search(eventId, eventType, domainId, from, to, pageable);
    }

}
