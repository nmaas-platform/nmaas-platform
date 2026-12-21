package net.geant.nmaas.webhooks.jobs;

import net.geant.nmaas.api.dto.webhooks.WebhookEventDto;
import net.geant.nmaas.api.dto.webhooks.WebhookEventTypeDto;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.KubernetesRepositoryManager;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.entities.KubernetesNmServiceInfo;
import net.geant.nmaas.orchestration.AppDeploymentRepositoryManager;
import net.geant.nmaas.orchestration.Identifier;
import net.geant.nmaas.orchestration.entities.AppDeployment;
import net.geant.nmaas.portal.persistence.entity.WebhookEventType;
import net.geant.nmaas.portal.persistence.entity.WebhookHistory;
import net.geant.nmaas.portal.persistence.repositories.DomainRepository;
import net.geant.nmaas.portal.persistence.repositories.WebhookHistoryRepository;
import net.geant.nmaas.portal.service.AutoWebhookTemplateService;
import net.geant.nmaas.portal.service.WebhookHistoryService;
import net.geant.nmaas.portal.service.impl.WebhookEventService;
import net.geant.nmaas.portal.service.impl.WebhookHistoryServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.modelmapper.ModelMapper;
import org.quartz.JobDataMap;
import org.quartz.JobDetail;
import org.quartz.JobExecutionContext;
import org.quartz.JobExecutionException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.security.GeneralSecurityException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppDeploymentJobTest {

    private final RestClient restClient = RestClient.create();
    private final WebhookEventService webhookEventService = mock(WebhookEventService.class);
    private final DomainRepository domainRepository = mock(DomainRepository.class);
    private final AppDeploymentRepositoryManager appDeploymentRepositoryManager = mock(AppDeploymentRepositoryManager.class);
    private final KubernetesRepositoryManager kubernetesRepositoryManager = mock(KubernetesRepositoryManager.class);
    private final WebhookHistoryRepository webhookHistoryRepository = mock(WebhookHistoryRepository.class);
    private final AutoWebhookTemplateService templateService = new AutoWebhookTemplateService();
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

    private final ModelMapper mapper = new ModelMapper();
    private final JsonMapper jsonMapper = new JsonMapper();

    private final Clock fixedClock = Clock.fixed(
            Instant.parse("2026-07-15T10:00:00Z"),
            ZoneId.of("Europe/Warsaw")
    );

    private final WebhookHistoryService webhookHistoryService = new WebhookHistoryServiceImpl(webhookHistoryRepository, domainRepository, mapper, jsonMapper, fixedClock, webhookEventService, restClient);

    @Test
    void shouldExecuteSampleJob() throws GeneralSecurityException {
        JobDataMap dataMap = new JobDataMap();
        dataMap.put("webhookId", 10L);
        dataMap.put("deploymentId", "id");
        JobDetail jobDetail = mock(JobDetail.class);
        when(jobDetail.getJobDataMap()).thenReturn(dataMap);
        JobExecutionContext jobExecutionContext = mock(JobExecutionContext.class);
        when(jobExecutionContext.getJobDetail()).thenReturn(jobDetail);
        WebhookEventDto webhookDto = new WebhookEventDto(10L, "webhook-name", "https://example.webhook-url.pl", WebhookEventTypeDto.APPLICATION_DEPLOYMENT);
        webhookDto.setTemplate("{\"deployment\": $APPDEPLOYMENT_DEPLOYMENTID, \"event\": $WEBHOOKEVENTTYPE}");
        when(webhookEventService.getById(10L)).thenReturn(webhookDto);
        when(appDeploymentRepositoryManager.load(Identifier.newInstance("id"))).thenReturn(
                new AppDeployment());
        when(kubernetesRepositoryManager.loadService(Identifier.newInstance("id"))).thenReturn(
                new KubernetesNmServiceInfo());

        AppDeploymentJob job = new AppDeploymentJob(restClient, webhookEventService, mapper, appDeploymentRepositoryManager, kubernetesRepositoryManager, webhookHistoryService, templateService, eventPublisher);
        assertThrows(JobExecutionException.class, () -> job.execute(jobExecutionContext));

        ArgumentCaptor<WebhookHistory> webhookHistoryCaptor = ArgumentCaptor.forClass(WebhookHistory.class);
        verify(webhookHistoryRepository).save(webhookHistoryCaptor.capture());
        WebhookHistory savedHistory = webhookHistoryCaptor.getValue();
        assertNotNull(savedHistory);
        assertEquals(WebhookEventType.APPLICATION_DEPLOYMENT, savedHistory.getEventType());
        assertEquals("https://example.webhook-url.pl", savedHistory.getUrl());
        assertNull(savedHistory.getResponseBody());
        assertNotNull(savedHistory.getExecutionTimestamp());
    }

}
