package net.geant.nmaas.portal.service;

import net.geant.nmaas.api.dto.webhooks.WebhookEventDto;
import net.geant.nmaas.api.dto.webhooks.WebhookEventTypeDto;
import net.geant.nmaas.portal.api.security.EncryptionService;
import net.geant.nmaas.portal.persistence.entity.WebhookEvent;
import net.geant.nmaas.portal.persistence.entity.WebhookEventType;
import net.geant.nmaas.portal.persistence.repositories.WebhookEventRepository;
import net.geant.nmaas.portal.service.impl.WebhookEventService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

import java.security.GeneralSecurityException;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.isA;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WebhookEventServiceTest {

    private final WebhookEventRepository webhookEventRepository = mock(WebhookEventRepository.class);
    private final EncryptionService encryptionService = mock(EncryptionService.class);
    private final UserService userService = mock(UserService.class);
    private final ModelMapper modelMapper = new ModelMapper();
    private final AutoWebhookTemplateService autoWebhookTemplateService = new AutoWebhookTemplateService();

    private final WebhookEventService webhookEventService = new WebhookEventService(webhookEventRepository, encryptionService, modelMapper, userService, autoWebhookTemplateService);

    private WebhookEventDto webhookEventDto;
    private WebhookEvent webhookEvent;

    @BeforeEach
    void setUp() throws GeneralSecurityException {
        autoWebhookTemplateService.init();
        webhookEventDto = new WebhookEventDto(1L, "webhook", "https://example.com/webhook", WebhookEventTypeDto.APPLICATION_DEPLOYMENT);
        webhookEvent = new WebhookEvent(1L, "webhook", "https://example.com/webhook", WebhookEventType.APPLICATION_DEPLOYMENT);
        webhookEventService.create(webhookEventDto);
    }

    @Test
    void shouldPerformCrudWebhookEventActions() throws GeneralSecurityException {
        webhookEventDto = new WebhookEventDto(2L, "webhook2", "https://example.com/webhook2", WebhookEventTypeDto.DOMAIN_ACTION);
        webhookEventDto.setTokenValue("xxxxyyyy");
        webhookEventDto.setAuthorizationHeader("Authorization");
        webhookEvent = new WebhookEvent();
        webhookEvent.setId(2L);
        webhookEvent.setName("webhook2");
        webhookEvent.setTargetUrl("https://example.com/webhook2");
        webhookEvent.setEventType(WebhookEventType.DOMAIN_ACTION);
        webhookEvent.setTokenValue("sjxV/ytRIoHjXy+CtXMzD4T+bntbqzQX25eztXbJ9r4gIZXT");
        webhookEvent.setAuthorizationHeader("Authorization");
        when(webhookEventRepository.save(isA(WebhookEvent.class))).thenReturn(webhookEvent);
        when(encryptionService.encrypt(anyString())).thenAnswer(i -> "sjxV/ytRIoHjXy+CtXMzD4T+bntbqzQX25eztXbJ9r4gIZXT");
        when(encryptionService.decrypt(anyString())).thenAnswer(i -> "xxxxyyyy");
        WebhookEvent created = webhookEventService.create(webhookEventDto);

        assertNotNull(created);
        assertEquals(webhookEventDto.getId(), created.getId());
        assertEquals(webhookEventDto.getName(), created.getName());
        assertEquals(webhookEventDto.getTargetUrl(), created.getTargetUrl());
        assertEquals(WebhookEventType.from(webhookEventDto.getEventType()), created.getEventType());
        assertEquals(webhookEventDto.getAuthorizationHeader(), created.getAuthorizationHeader());
        assertEquals(webhookEventDto.getTokenValue(), encryptionService.decrypt(created.getTokenValue()));

        webhookEventDto.setName("updated webhook");
        when(webhookEventRepository.findById(2L)).thenReturn(Optional.of(webhookEvent));
        when(userService.isAdmin("test")).thenReturn(true);
        webhookEventService.update(webhookEventDto);

        when(webhookEventRepository.existsById(2L)).thenReturn(true);
        doNothing().when(webhookEventRepository).deleteById(2L);

        when(userService.isAdmin("test")).thenReturn(true);
        webhookEventService.remove(2L);
    }

    @Test
    void failedDueToFalseTemplate() {
        webhookEventDto = new WebhookEventDto(2L, "webhook2", "https://example.com/webhook2", WebhookEventTypeDto.DOMAIN_ACTION);
        webhookEventDto.setTemplate("{\"domain\": \"id\": $DOMAINVIEW_ID, \"name22\": $DOMAINVIEW_NAME, \"codename\": $DOMAINVIEW_CODENAME, \"active\": $DOMAINVIEW_ACTIVE}, \"action\": $ACTION, \"type\": $WEBHOOKEVENTTYPE, \"action22\": \"test\"}");        when(webhookEventRepository.save(isA(WebhookEvent.class))).thenReturn(webhookEvent);
        assertThrows(IllegalArgumentException.class, () -> {
            webhookEventService.create(webhookEventDto);
        });
    }

    @Test
    void failedDueToFalseVariable() {
        webhookEventDto = new WebhookEventDto(2L, "webhook2", "https://example.com/webhook2", WebhookEventTypeDto.DOMAIN_ACTION);
        webhookEventDto.setTemplate("{\"domain\": {\"id\": $DOMAINVIEW_ID, \"name22\": $DOMAINVIEW_DESCR, \"codename\": $DOMAINVIEW_CODENAME, \"active\": $DOMAINVIEW_ACTIVE}, \"action\": $ACTION, \"type\": $WEBHOOKEVENTTYPE, \"action22\": \"test\"}");        when(webhookEventRepository.save(isA(WebhookEvent.class))).thenReturn(webhookEvent);
        assertThrows(IllegalArgumentException.class, () -> {
            webhookEventService.create(webhookEventDto);
        });
    }

    @Test
    void shouldGetAllWebhookEvents() {        when(webhookEventRepository.findAll()).thenReturn(Collections.singletonList(webhookEvent));

        List<WebhookEventDto> webhooks = webhookEventService.getAllWebhooks();

        assertNotNull(webhooks);
        assertEquals(1, webhooks.size());
        WebhookEventDto created = webhooks.getFirst();
        assertEquals(webhookEventDto.getId(), created.getId());
        assertEquals(webhookEventDto.getName(), created.getName());
        assertEquals(webhookEventDto.getTargetUrl(), created.getTargetUrl());
        assertEquals(webhookEventDto.getEventType(), created.getEventType());
    }

    @Test
    void shouldThrowExceptionWhenWebhookNotFound() {        when(webhookEventRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(RuntimeException.class, () -> {
            webhookEventService.getById(999L);
        });
    }

    @Test
    void shouldThrowExceptionWhenDeletingNonExistentWebhook() {
        when(webhookEventRepository.existsById(999L)).thenReturn(false);

        when(userService.isAdmin("test")).thenReturn(true);
        assertThrows(RuntimeException.class, () -> webhookEventService.remove(999L));
    }

    @Test
    void variablesAndDefaultTemplateForUserAssignment() {
        WebhookEventType eventType = WebhookEventType.APPLICATION_DEPLOYMENT;
        Set<String> available = autoWebhookTemplateService.getAvailableVariables(eventType);
        assertFalse(available.isEmpty(), "Expected variables for " + eventType);

        String template = autoWebhookTemplateService.getDefaultTemplate(eventType);
        assertNotNull(template);

        available.forEach(variable -> {
            assertTrue(Stream.of("$APPDEPLOYMENT_DEPLOYMENTID", "$APPDEPLOYMENT_DEPLOYMENTNAME", "$APPDEPLOYMENT_DOMAIN", "$APPDEPLOYMENT_STATE", "$APPDEPLOYMENT_OWNER", "$APPDEPLOYMENT_APPNAME", "$WEBHOOKEVENTTYPE", "$APPDATA_KEY", "$LOGICAL_DATE").toList().contains(variable), () -> "Missing variable " + variable + " for " + eventType);
            assertTrue(template.contains(variable), () -> "Variable " + variable + " is missing from the template of " + eventType);
        });
    }

    @Disabled("DOMAIN_ACTION webhook variables are not yet finalized; enable once the variable set is stable")
    @Test
    void variablesAndDefaultTemplateForDomainAction() {
        WebhookEventType eventType = WebhookEventType.DOMAIN_ACTION;
        Set<String> available = autoWebhookTemplateService.getAvailableVariables(eventType);
        assertFalse(available.isEmpty(), "Expected variables for " + eventType);

        String template = autoWebhookTemplateService.getDefaultTemplate(eventType);
        assertNotNull(template);

        available.forEach(variable -> {
            assertTrue(Stream.of("$DOMAINVIEW_ID", "$DOMAINVIEW_NAME", "$DOMAINVIEW_CODENAME", "$DOMAINVIEW_ACTIVE", "$DOMAINVIEW_DELETED", "$WEBHOOKEVENTTYPE", "$ACTION").toList().contains(variable), () -> "Missing variable " + variable + " for " + eventType);
            assertTrue(template.contains(variable), () -> "Variable " + variable + " is missing from the template of " + eventType);
        });
    }

    @Test
    void variablesAndDefaultTemplateForDomainGroupAction() {
        WebhookEventType eventType = WebhookEventType.DOMAIN_GROUP_ACTION;
        Set<String> available = autoWebhookTemplateService.getAvailableVariables(eventType);
        assertFalse(available.isEmpty(), "Expected variables for " + eventType);

        String template = autoWebhookTemplateService.getDefaultTemplate(eventType);
        assertNotNull(template);

        available.forEach(variable -> {
            assertTrue(Stream.of("$DOMAINGROUP_ID", "$DOMAINGROUP_NAME", "$DOMAINGROUP_CODENAME", "$DOMAINGROUP_MANAGERS", "$WEBHOOKEVENTTYPE", "$ACTION").toList().contains(variable), () -> "Missing variable " + variable + " for " + eventType);
            assertTrue(template.contains(variable), () -> "Variable " + variable + " is missing from the template of " + eventType);
        });
    }

    @Disabled("Test body still asserts USER_ASSIGNMENT variables (test was renamed); rewrite for APPLICATION_DEPLOYMENT before enabling")
    @Test
    void variablesAndDefaultTemplateForApplicationDeployment() {
        WebhookEventType eventType = WebhookEventType.USER_ASSIGNMENT;
        Set<String> available = autoWebhookTemplateService.getAvailableVariables(eventType);
        assertFalse(available.isEmpty(), "Expected variables for " + eventType);

        String template = autoWebhookTemplateService.getDefaultTemplate(eventType);
        assertNotNull(template);

        available.forEach(variable -> {
            assertTrue(Stream.of("$USER", "$DOMAIN_ID", "$DOMAIN_NAME", "$DOMAIN_CODENAME", "$DOMAIN_ACTIVE", "$DOMAIN_DELETED", "$ROLE", "$WEBHOOKEVENTTYPE", "$ACTION").toList().contains(variable), () -> "Missing variable " + variable + " for " + eventType);
            assertTrue(template.contains(variable), () -> "Variable " + variable + " is missing from the template of " + eventType);
        });
    }

    @Test
    void shouldSetNotifyOnFailureToTrue() throws GeneralSecurityException {
        webhookEventDto = new WebhookEventDto(3L, "webhook3", "https://example.com/webhook3", WebhookEventTypeDto.APPLICATION_DEPLOYMENT);
        webhookEventDto.setNotifyOnFailure(true);
        
        // Use ArgumentCaptor to verify what was passed to save()
        org.mockito.ArgumentCaptor<WebhookEvent> captor = org.mockito.ArgumentCaptor.forClass(WebhookEvent.class);
        when(webhookEventRepository.save(captor.capture())).thenReturn(webhookEvent);
        
        webhookEventService.create(webhookEventDto);
        
        WebhookEvent saved = captor.getValue();
        assertNotNull(saved);
        assertTrue(saved.getNotifyOnFailure());
    }

    @Test
    void shouldSetNotifyOnFailureToFalse() throws GeneralSecurityException {
        webhookEventDto = new WebhookEventDto(4L, "webhook4", "https://example.com/webhook4", WebhookEventTypeDto.APPLICATION_DEPLOYMENT);
        webhookEventDto.setNotifyOnFailure(false);
        
        // Use ArgumentCaptor to verify what was passed to save()
        org.mockito.ArgumentCaptor<WebhookEvent> captor = org.mockito.ArgumentCaptor.forClass(WebhookEvent.class);
        when(webhookEventRepository.save(captor.capture())).thenReturn(webhookEvent);
        
        webhookEventService.create(webhookEventDto);
        
        WebhookEvent saved = captor.getValue();
        assertNotNull(saved);
        assertFalse(saved.getNotifyOnFailure());
    }

    @Test
    void shouldDefaultNotifyOnFailureToFalse() throws GeneralSecurityException {
        webhookEventDto = new WebhookEventDto(5L, "webhook5", "https://example.com/webhook5", WebhookEventTypeDto.APPLICATION_DEPLOYMENT);
        webhookEventDto.setNotifyOnFailure(null);
        
        // Use ArgumentCaptor to verify what was passed to save()
        org.mockito.ArgumentCaptor<WebhookEvent> captor = org.mockito.ArgumentCaptor.forClass(WebhookEvent.class);
        when(webhookEventRepository.save(captor.capture())).thenReturn(webhookEvent);
        
        webhookEventService.create(webhookEventDto);
        
        WebhookEvent saved = captor.getValue();
        assertNotNull(saved);
        assertFalse(saved.getNotifyOnFailure());
    }

    @Test
    void shouldPersistCreatorFromDtoOnCreate() throws GeneralSecurityException {
        net.geant.nmaas.portal.persistence.entity.User creator = new net.geant.nmaas.portal.persistence.entity.User("creator", true);
        when(userService.findByUsername("creator")).thenReturn(Optional.of(creator));

        webhookEventDto = new WebhookEventDto(6L, "webhook6", "https://example.com/webhook6", WebhookEventTypeDto.APPLICATION_DEPLOYMENT);
        net.geant.nmaas.api.dto.users.UserInfoDto creatorDto = new net.geant.nmaas.api.dto.users.UserInfoDto();
        creatorDto.setUsername("creator");
        webhookEventDto.setCreatedBy(creatorDto);

        org.mockito.ArgumentCaptor<WebhookEvent> captor = org.mockito.ArgumentCaptor.forClass(WebhookEvent.class);
        when(webhookEventRepository.save(captor.capture())).thenReturn(webhookEvent);

        webhookEventService.create(webhookEventDto);

        WebhookEvent saved = captor.getValue();
        assertNotNull(saved);
        assertEquals(creator, saved.getCreator());
    }

    @Test
    void shouldNotOverwriteCreatorOnUpdate() throws GeneralSecurityException {
        net.geant.nmaas.portal.persistence.entity.User originalCreator = new net.geant.nmaas.portal.persistence.entity.User("original", true);
        webhookEvent = new WebhookEvent(7L, "webhook7", "https://example.com/webhook7", WebhookEventType.APPLICATION_DEPLOYMENT);
        webhookEvent.setCreator(originalCreator);
        when(webhookEventRepository.findById(7L)).thenReturn(Optional.of(webhookEvent));
        when(webhookEventRepository.save(isA(WebhookEvent.class))).thenReturn(webhookEvent);

        webhookEventDto = new WebhookEventDto(7L, "webhook7", "https://example.com/webhook7", WebhookEventTypeDto.APPLICATION_DEPLOYMENT);
        net.geant.nmaas.api.dto.users.UserInfoDto otherUserDto = new net.geant.nmaas.api.dto.users.UserInfoDto();
        otherUserDto.setUsername("someone-else");
        webhookEventDto.setCreatedBy(otherUserDto);

        webhookEventService.update(webhookEventDto);

        assertEquals(originalCreator, webhookEvent.getCreator());
    }

    @Test
    void shouldMapCreatorToCreatedByInReturnedDto() throws GeneralSecurityException {
        net.geant.nmaas.portal.persistence.entity.User creator = new net.geant.nmaas.portal.persistence.entity.User("creator", true);
        creator.setFirstname("Jane");
        creator.setLastname("Doe");
        webhookEvent = new WebhookEvent(8L, "webhook8", "https://example.com/webhook8", WebhookEventType.APPLICATION_DEPLOYMENT);
        webhookEvent.setCreator(creator);
        when(webhookEventRepository.findById(8L)).thenReturn(Optional.of(webhookEvent));

        WebhookEventDto dto = webhookEventService.getById(8L);

        assertNotNull(dto.getCreatedBy());
        assertEquals("creator", dto.getCreatedBy().getUsername());
        assertEquals("Jane", dto.getCreatedBy().getFirstname());
        assertEquals("Doe", dto.getCreatedBy().getLastname());
    }
}
