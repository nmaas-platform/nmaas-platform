package net.geant.nmaas.webhooks;

import lombok.RequiredArgsConstructor;
import net.geant.nmaas.api.dto.domains.DomainBaseDto;
import net.geant.nmaas.api.dto.domains.DomainGroupDto;
import net.geant.nmaas.orchestration.Identifier;
import net.geant.nmaas.orchestration.entities.AppDeployment;
import net.geant.nmaas.orchestration.repositories.AppDeploymentRepository;
import net.geant.nmaas.portal.events.ApplicationDeployedEvent;
import net.geant.nmaas.portal.events.ApplicationRemovedEvent;
import net.geant.nmaas.portal.events.DomainCreatedEvent;
import net.geant.nmaas.portal.events.DomainGroupChangedEvent;
import net.geant.nmaas.portal.events.DomainRemovalEvent;
import net.geant.nmaas.portal.events.UserDomainAssignmentEvent;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.WebhookEventType;
import net.geant.nmaas.portal.persistence.repositories.WebhookEventRepository;
import net.geant.nmaas.scheduling.ScheduleManager;
import net.geant.nmaas.utils.logging.LogLevel;
import net.geant.nmaas.utils.logging.Loggable;
import net.geant.nmaas.webhooks.jobs.AppDeploymentJob;
import net.geant.nmaas.webhooks.jobs.AppRemovalJob;
import net.geant.nmaas.webhooks.jobs.DomainActionJob;
import net.geant.nmaas.webhooks.jobs.DomainGroupActionJob;
import net.geant.nmaas.webhooks.jobs.UserDomainAssignmentJob;
import org.modelmapper.ModelMapper;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class WebhooksEventListener {

    private static final String ACTION = "action";
    private static final String WEBHOOK_ID = "webhookId";

    private final WebhookEventRepository webhookEventRepository;
    private final AppDeploymentRepository appDeploymentRepository;
    private final ScheduleManager scheduleManager;
    private final ModelMapper modelMapper;

    @EventListener
    @Loggable(LogLevel.INFO)
    @Transactional
    public void trigger(DomainCreatedEvent event) {
        final Domain domain = event.getDomainEntity();
        final DomainBaseDto body = modelMapper.map(domain, DomainBaseDto.class);
        webhookEventRepository.findIdByEventType(WebhookEventType.DOMAIN_ACTION)
                .forEach(id ->
                        scheduleManager.createOneTimeJob(
                                DomainActionJob.class,
                                "DomainCreate_" + id + "_" + domain.getId(),
                                Map.of(WEBHOOK_ID, id, "domain", body, ACTION, "create")
                        )
                );
    }

    @EventListener
    @Loggable(LogLevel.INFO)
    @Transactional
    public void trigger(DomainRemovalEvent event) {
        final DomainBaseDto domain = DomainBaseDto.fromDto(event.getDomain());
        String action = event.isHardRemoval() ? "delete" : "softDelete";
        webhookEventRepository.findIdByEventType(WebhookEventType.DOMAIN_ACTION)
                .forEach(id ->
                        scheduleManager.createOneTimeJob(
                                DomainActionJob.class,
                                "Domain" + action + "_" + id + "_" + domain.getId(),
                                Map.of(WEBHOOK_ID, id, "domain", domain, ACTION, action)
                        )
                );
    }

    @EventListener
    @Loggable(LogLevel.INFO)
    @Transactional
    public void trigger(DomainGroupChangedEvent event) {
        final DomainGroupDto domainGroup = event.getDomainGroup();
        domainGroup.setManagers(null);
        domainGroup.setApplicationStatePerDomain(null);
        webhookEventRepository.findIdByEventType(WebhookEventType.DOMAIN_GROUP_ACTION)
                .forEach(id ->
                        scheduleManager.createOneTimeJob(
                                DomainGroupActionJob.class,
                                "DomainGroup_" + id + "_" + domainGroup.getId() + "_" + LocalDateTime.now(),
                                Map.of(WEBHOOK_ID, id, ACTION, event.getAction(), "domainGroup", domainGroup)
                        )
                );
    }

    @EventListener
    @Loggable(LogLevel.INFO)
    public void trigger(UserDomainAssignmentEvent event) {
        webhookEventRepository.findIdByEventTypeAndDomain(WebhookEventType.USER_ASSIGNMENT, event.getDomainId())
                .forEach(id ->
                        scheduleManager.createOneTimeJob(
                                UserDomainAssignmentJob.class,
                                "UserDomainAssignmentJobCreate_" + id + "_user" + event.getUserId() + "_domain" + event.getDomainId() + "_" + LocalDateTime.now(),
                                Map.of(WEBHOOK_ID, id, "domainId", event.getDomainId(), "userId", event.getUserId(), "role", event.getRole(), ACTION, event.getAction())
                        )
                );
    }

    @EventListener
    @Loggable(LogLevel.INFO)
    public void trigger(ApplicationDeployedEvent event) {
        final String domainCodename = appDeploymentRepository.findByDeploymentId(Identifier.newInstance(event.getDeploymentId()))
                .map(AppDeployment::getDomain)
                .orElse("");
        webhookEventRepository.findIdByEventTypeAndDomain(WebhookEventType.APPLICATION_DEPLOYMENT, domainCodename)
                .forEach(id ->
                        scheduleManager.createOneTimeJob(
                                AppDeploymentJob.class,
                                "AppDeploymentJob_" + id + "_" + event.getDeploymentId() + "_time" + LocalDateTime.now(),
                                Map.of(WEBHOOK_ID, id, "deploymentId", event.getDeploymentId())
                        )
                );
    }

    @EventListener
    @Loggable(LogLevel.INFO)
    public void trigger(ApplicationRemovedEvent event) {
        final String domainCodename = appDeploymentRepository.findByDeploymentId(Identifier.newInstance(event.getDeploymentId()))
                .map(AppDeployment::getDomain)
                .orElse("");
        webhookEventRepository.findIdByEventTypeAndDomain(WebhookEventType.APPLICATION_REMOVAL, domainCodename)
                .forEach(id ->
                        scheduleManager.createOneTimeJob(
                                AppRemovalJob.class,
                                "AppRemovalJob_" + id + "_" + event.getDeploymentId() + "_time" + LocalDateTime.now(),
                                Map.of(WEBHOOK_ID, id, "deploymentId", event.getDeploymentId())
                        )
                );
    }

}
