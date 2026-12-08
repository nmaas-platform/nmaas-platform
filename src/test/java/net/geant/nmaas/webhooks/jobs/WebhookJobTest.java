package net.geant.nmaas.webhooks.jobs;

import net.geant.nmaas.api.dto.users.UserInfoDto;
import net.geant.nmaas.api.dto.webhooks.WebhookEventDto;
import net.geant.nmaas.api.dto.webhooks.WebhookEventTypeDto;
import net.geant.nmaas.notifications.MailAttributes;
import net.geant.nmaas.notifications.NotificationEvent;
import net.geant.nmaas.notifications.templates.MailType;
import net.geant.nmaas.portal.service.AutoWebhookTemplateService;
import net.geant.nmaas.portal.service.WebhookHistoryService;
import net.geant.nmaas.portal.service.impl.WebhookEventService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebhookJobTest {

    @Mock
    private RestClient restClient;
    
    @Mock
    private WebhookEventService webhookEventService;
    
    @Mock
    private ModelMapper modelMapper;
    
    @Mock
    private WebhookHistoryService webhookHistoryService;
    
    @Mock
    private AutoWebhookTemplateService templateService;
    
    @Mock
    private ApplicationEventPublisher eventPublisher;
    
    private TestWebhookJob webhookJob;
    
    @BeforeEach
    void setUp() {
        webhookJob = new TestWebhookJob(restClient, webhookEventService, modelMapper, 
                webhookHistoryService, templateService, eventPublisher);
    }
    
    @Test
    void testSendFailureNotification_WithCreatorAndNotifyEnabled() {
        // Arrange
        WebhookEventDto webhook = createTestWebhook(true);
        Exception error = new RuntimeException("Connection refused");
        
        // Act - use reflection to call private method
        try {
            java.lang.reflect.Method method = WebhookJob.class.getDeclaredMethod(
                "sendFailureNotification", WebhookEventDto.class, Exception.class);
            method.setAccessible(true);
            method.invoke(webhookJob, webhook, error);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        
        // Assert
        ArgumentCaptor<NotificationEvent> eventCaptor = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        
        NotificationEvent event = eventCaptor.getValue();
        MailAttributes attributes = event.getMailAttributes();
        
        assertEquals(MailType.WEBHOOK_EXECUTION_FAILED, attributes.getMailType());
        assertEquals("test-webhook", attributes.getOtherAttributes().get("webhookName"));
        assertEquals("APPLICATION_DEPLOYMENT", attributes.getOtherAttributes().get("webhookEventType"));
        assertEquals("http://example.com/webhook", attributes.getOtherAttributes().get("targetUrl"));
        assertEquals("testuser", attributes.getOtherAttributes().get("creatorUsername"));
        assertEquals("Connection refused", attributes.getOtherAttributes().get("errorMessage"));
    }
    
    @Test
    void testSendFailureNotification_WithNullCreator() {
        // Arrange
        WebhookEventDto webhook = createTestWebhook(true);
        webhook.setCreatedBy(null);
        Exception error = new RuntimeException("Connection refused");
        
        // Act - use reflection to call private method
        try {
            java.lang.reflect.Method method = WebhookJob.class.getDeclaredMethod(
                "sendFailureNotification", WebhookEventDto.class, Exception.class);
            method.setAccessible(true);
            method.invoke(webhookJob, webhook, error);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        
        // Assert - notification should not be sent when creator is null
        verify(eventPublisher, never()).publishEvent(any(NotificationEvent.class));
    }
    
    private WebhookEventDto createTestWebhook(boolean notifyOnFailure) {
        WebhookEventDto dto = new WebhookEventDto();
        dto.setId(1L);
        dto.setName("test-webhook");
        dto.setTargetUrl("http://example.com/webhook");
        dto.setEventType(WebhookEventTypeDto.APPLICATION_DEPLOYMENT);
        dto.setNotifyOnFailure(notifyOnFailure);
        
        if (notifyOnFailure) {
            UserInfoDto creator = new UserInfoDto();
            creator.setId(1L);
            creator.setUsername("testuser");
            creator.setFirstname("Test");
            creator.setLastname("User");
            dto.setCreatedBy(creator);
        }
        
        return dto;
    }
    
    /**
     * Concrete implementation of WebhookJob for testing
     */
    private static class TestWebhookJob extends WebhookJob {
        
        public TestWebhookJob(RestClient restClient, WebhookEventService webhookEventService, 
                             ModelMapper modelMapper, WebhookHistoryService webhookHistoryService,
                             AutoWebhookTemplateService templateService, 
                             ApplicationEventPublisher eventPublisher) {
            super(restClient, webhookEventService, modelMapper, webhookHistoryService, 
                  templateService, eventPublisher);
        }
        
        @Override
        public void execute(org.quartz.JobExecutionContext context) 
                throws org.quartz.JobExecutionException {
            // Not used in these tests
        }
    }
}