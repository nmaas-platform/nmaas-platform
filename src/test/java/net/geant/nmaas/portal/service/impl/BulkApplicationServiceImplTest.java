package net.geant.nmaas.portal.service.impl;

import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.api.dto.bulks.BulkQueueDto;
import net.geant.nmaas.api.dto.users.UserInfoDto;
import net.geant.nmaas.nmservice.configuration.entities.AppConfigurationSpec;
import net.geant.nmaas.nmservice.deployment.bulks.BulkDeploymentQueueEntry;
import net.geant.nmaas.nmservice.deployment.bulks.BulkDeploymentQueueRepository;
import net.geant.nmaas.nmservice.deployment.bulks.BulkDeploymentQueueService;
import net.geant.nmaas.orchestration.AppDeploymentMonitor;
import net.geant.nmaas.orchestration.AppDeploymentRepositoryManager;
import net.geant.nmaas.orchestration.AppLifecycleManager;
import net.geant.nmaas.orchestration.AppLifecycleState;
import net.geant.nmaas.orchestration.Identifier;
import net.geant.nmaas.orchestration.events.app.AppAutoDeploymentReviewEvent;
import net.geant.nmaas.orchestration.events.app.AppAutoDeploymentStatusUpdateEvent;
import net.geant.nmaas.portal.api.bulk.CsvApplication;
import net.geant.nmaas.portal.api.exceptions.MissingElementException;
import net.geant.nmaas.portal.persistence.entity.AppInstance;
import net.geant.nmaas.portal.persistence.entity.Application;
import net.geant.nmaas.portal.persistence.entity.ApplicationBase;
import net.geant.nmaas.portal.persistence.entity.BulkDeployment;
import net.geant.nmaas.portal.persistence.entity.BulkDeploymentEntry;
import net.geant.nmaas.portal.persistence.entity.BulkDeploymentState;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.persistence.repositories.BulkDeploymentEntryRepository;
import net.geant.nmaas.portal.persistence.repositories.BulkDeploymentRepository;
import net.geant.nmaas.portal.service.ApplicationBaseService;
import net.geant.nmaas.portal.service.ApplicationInstanceService;
import net.geant.nmaas.portal.service.ApplicationService;
import net.geant.nmaas.portal.service.ApplicationSubscriptionService;
import net.geant.nmaas.portal.service.BulkApplicationService;
import net.geant.nmaas.portal.service.ConfigurationManager;
import net.geant.nmaas.portal.service.DomainService;
import net.geant.nmaas.portal.service.UserService;
import org.apache.commons.collections4.multimap.HashSetValuedHashMap;
import org.junit.jupiter.api.Test;
import org.mockito.AdditionalAnswers;
import org.mockito.ArgumentCaptor;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEvent;
import tools.jackson.databind.json.JsonMapper;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static net.geant.nmaas.portal.persistence.entity.BulkDeploymentState.COMPLETED;
import static net.geant.nmaas.portal.persistence.entity.BulkDeploymentState.PENDING;
import static net.geant.nmaas.portal.persistence.entity.BulkDeploymentState.PROCESSING;
import static net.geant.nmaas.portal.persistence.entity.BulkType.APPLICATION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@Slf4j
class BulkApplicationServiceImplTest {

    private static final String TEST_APP_NAME = "testApplication";
    private static final String TEST_APP_VERSION = "testVersion";

    private final ApplicationBaseService applicationBaseService = mock(ApplicationBaseService.class);
    private final ApplicationService applicationService = mock(ApplicationService.class);
    private final DomainService domainService = mock(DomainService.class);
    private final ApplicationSubscriptionService applicationSubscriptionService = mock(ApplicationSubscriptionService.class);
    private final ApplicationInstanceService applicationInstanceService = mock(ApplicationInstanceService.class);
    private final AppDeploymentMonitor appDeploymentMonitor = mock(AppDeploymentMonitor.class);
    private final AppLifecycleManager appLifecycleManager = mock(AppLifecycleManager.class);
    private final BulkDeploymentRepository bulkDeploymentRepository = mock(BulkDeploymentRepository.class);
    private final BulkDeploymentEntryRepository bulkDeploymentEntryRepository = mock(BulkDeploymentEntryRepository.class);

    private final UserService userService = mock(UserService.class);
    private final ModelMapper modelMapper = new ModelMapper();

    private final BulkDeploymentQueueRepository bulkDeploymentQueueRepository = mock(BulkDeploymentQueueRepository.class);
    private final BulkDeploymentQueueService bulkDeploymentQueueService = mock(BulkDeploymentQueueService.class);
    private final AppDeploymentRepositoryManager appDeploymentRepositoryManager = mock(AppDeploymentRepositoryManager.class);
    private final ConfigurationManager configurationManager = mock(ConfigurationManager.class);

    final BulkApplicationService bulkApplicationService = new BulkApplicationServiceImpl(applicationBaseService, applicationService,
            domainService, applicationSubscriptionService, userService, applicationInstanceService, appDeploymentMonitor, appLifecycleManager,
            bulkDeploymentRepository, bulkDeploymentEntryRepository, modelMapper, bulkDeploymentQueueRepository,
            appDeploymentRepositoryManager, configurationManager, new JsonMapper());

    @Test
    void shouldHandleBulkDeployment() {
        HashSetValuedHashMap<String, String> parameters = new HashSetValuedHashMap<>();
        parameters.put("param.key1", "value1");
        CsvApplication csvApplication = new CsvApplication("domain1", "testAppInstance", TEST_APP_VERSION, parameters);
        Domain domain = new Domain(1L, "domain1", "domain1");
        Domain global = new Domain(0L, "GLOBAL", "GLOBAL");
        ApplicationBase applicationBase = new ApplicationBase(110L, TEST_APP_NAME);
        when(applicationBaseService.exists(TEST_APP_NAME)).thenReturn(true);
        when(applicationBaseService.findByName(TEST_APP_NAME)).thenReturn(applicationBase);
        Application application = new Application(1L, TEST_APP_NAME, TEST_APP_VERSION);
        application.setAppConfigurationSpec(new AppConfigurationSpec());
        when(applicationService.findApplication(TEST_APP_NAME, TEST_APP_VERSION)).thenReturn(Optional.of(application));
        when(domainService.findDomain(anyString())).thenReturn(Optional.of(domain));
        when(domainService.getGlobalDomain()).thenReturn(Optional.of(global));
        when(applicationInstanceService.isNameAvailableInDomain(anyString(), any())).thenReturn(true);
        AppInstance appInstance = new AppInstance(application, domain, "testAppInstance", false);
        appInstance.setId(100L);
        when(applicationInstanceService.create(any(Domain.class), any(Application.class), anyString(), anyBoolean())).thenReturn(appInstance);
        when(bulkDeploymentEntryRepository.save(any(BulkDeploymentEntry.class))).then(AdditionalAnswers.returnsFirstArg());
        when(bulkDeploymentRepository.save(any(BulkDeployment.class))).thenReturn(new BulkDeployment());
        User user = new User("Test");
        user.setId(1L);
        when(userService.findById(any())).thenReturn(Optional.of(user));

        bulkApplicationService.handleBulkDeployment(TEST_APP_NAME, List.of(csvApplication), testUser(), 2);

        verify(applicationSubscriptionService).subscribe(110L, domain.getId(), true);
        verify(appLifecycleManager).initApplicationDeployment(any());
        ArgumentCaptor<AppInstance> appInstanceArgumentCaptor = ArgumentCaptor.forClass(AppInstance.class);
        verify(applicationInstanceService, times(2)).update(appInstanceArgumentCaptor.capture());
        Map<String, String> deploymentParametersMap = new JsonMapper().readValue(
                appInstanceArgumentCaptor.getAllValues().get(1).getConfiguration(), Map.class
        );
        assertEquals("value1", deploymentParametersMap.get("key1"));
        verify(bulkDeploymentEntryRepository).save(any());
        ArgumentCaptor<BulkDeployment> bulkDeploymentArgumentCaptor = ArgumentCaptor.forClass(BulkDeployment.class);
        verify(bulkDeploymentRepository).save(bulkDeploymentArgumentCaptor.capture());
        BulkDeployment bulkDeployment = bulkDeploymentArgumentCaptor.getValue();
        assertEquals(PROCESSING, bulkDeployment.getState());
        assertEquals(APPLICATION, bulkDeployment.getType());
        assertEquals(testUser().getId(), bulkDeployment.getCreator().getId());
        assertEquals(1, bulkDeployment.getEntries().size());
        assertEquals(PENDING, bulkDeployment.getEntries().getFirst().getState());
    }

    @Test
    void shouldHandleDeploymentStatusUpdate() {
        Identifier bulkDeploymentId = Identifier.newInstance(1L);
        Identifier deploymentId = Identifier.newInstance(2L);
        AppAutoDeploymentStatusUpdateEvent event = new AppAutoDeploymentStatusUpdateEvent(this, bulkDeploymentId, deploymentId);
        when(bulkDeploymentEntryRepository.findById(bulkDeploymentId.longValue())).thenReturn(Optional.of(new BulkDeploymentEntry()));
        when(appDeploymentMonitor.state(deploymentId)).thenReturn(AppLifecycleState.APPLICATION_DEPLOYMENT_VERIFIED);

        ApplicationEvent result = bulkApplicationService.handleDeploymentStatusUpdate(event);

        ArgumentCaptor<BulkDeploymentEntry> bulkDeploymentEntryArgumentCaptor = ArgumentCaptor.forClass(BulkDeploymentEntry.class);
        verify(bulkDeploymentEntryRepository).save(bulkDeploymentEntryArgumentCaptor.capture());
        BulkDeploymentEntry bulkDeploymentEntry = bulkDeploymentEntryArgumentCaptor.getValue();
        assertEquals(COMPLETED, bulkDeploymentEntry.getState());
        assertInstanceOf(AppAutoDeploymentReviewEvent.class, result);
    }

    @Test
    void shouldHandleDeploymentStatusUpdateAndTriggerAnotherCheck() {
        Identifier bulkDeploymentId = Identifier.newInstance(1L);
        Identifier deploymentId = Identifier.newInstance(2L);
        AppAutoDeploymentStatusUpdateEvent event = new AppAutoDeploymentStatusUpdateEvent(this, bulkDeploymentId, deploymentId);
        event.setWaitIntervalBeforeNextCheckInSeconds(1);
        when(bulkDeploymentEntryRepository.findById(bulkDeploymentId.longValue())).thenReturn(Optional.of(new BulkDeploymentEntry()));
        when(appDeploymentMonitor.state(deploymentId)).thenReturn(AppLifecycleState.APPLICATION_DEPLOYMENT_VERIFICATION_IN_PROGRESS);

        ApplicationEvent result = bulkApplicationService.handleDeploymentStatusUpdate(event);

        verify(bulkDeploymentEntryRepository, times(0)).save(any(BulkDeploymentEntry.class));
        assertNotNull(result);
        assertInstanceOf(AppAutoDeploymentStatusUpdateEvent.class, result);
    }

    @Test
    void shouldHandleDeploymentStatusUpdateAndTimeout() {
        Identifier bulkDeploymentId = Identifier.newInstance(1L);
        Identifier deploymentId = Identifier.newInstance(2L);
        AppAutoDeploymentStatusUpdateEvent event = new AppAutoDeploymentStatusUpdateEvent(this, bulkDeploymentId, deploymentId);
        event.setEventTimeOutInSeconds(1);
        event.setWaitIntervalBeforeNextCheckInSeconds(2);
        when(bulkDeploymentEntryRepository.findById(bulkDeploymentId.longValue())).thenReturn(Optional.of(new BulkDeploymentEntry()));
        when(appDeploymentMonitor.state(deploymentId)).thenReturn(AppLifecycleState.APPLICATION_DEPLOYMENT_VERIFICATION_IN_PROGRESS);

        ApplicationEvent result = bulkApplicationService.handleDeploymentStatusUpdate(event);

        ArgumentCaptor<BulkDeploymentEntry> argumentCaptor = ArgumentCaptor.forClass(BulkDeploymentEntry.class);
        verify(bulkDeploymentEntryRepository).save(argumentCaptor.capture());
        assertEquals(BulkDeploymentState.FAILED, argumentCaptor.getValue().getState());
        assertInstanceOf(AppAutoDeploymentReviewEvent.class, result);
    }

    @Test
    void shouldHandleDeploymentReview() {
        AppAutoDeploymentReviewEvent event = new AppAutoDeploymentReviewEvent(this);
        User user = new User("Test");
        user.setId(1L);
        BulkDeployment bAppToBeCompleted = new BulkDeployment(
                1L, user, OffsetDateTime.now(), PROCESSING, APPLICATION,
                new ArrayList<>(List.of(new BulkDeploymentEntry(10L, APPLICATION, COMPLETED, true, null))), 2, false, null);
        BulkDeployment bAppProcessing = new BulkDeployment(
                2L, user, OffsetDateTime.now(), PROCESSING, APPLICATION,
                new ArrayList<>(List.of(new BulkDeploymentEntry(11L, APPLICATION, PROCESSING, true, null))), 2, false, null);
        when(bulkDeploymentRepository.findByTypeAndState(APPLICATION, PROCESSING))
                .thenReturn(List.of(bAppToBeCompleted, bAppProcessing));

        bulkApplicationService.handleDeploymentReview(event);

        verify(bulkDeploymentRepository).findByTypeAndState(APPLICATION, PROCESSING);
        ArgumentCaptor<BulkDeployment> bulkDeploymentArgumentCaptor = ArgumentCaptor.forClass(BulkDeployment.class);
        verify(bulkDeploymentRepository, times(1)).save(bulkDeploymentArgumentCaptor.capture());
        assertEquals(COMPLETED, bulkDeploymentArgumentCaptor.getValue().getState());
    }

    @Test
    void shouldGetQueueDetails() {
        List<BulkDeploymentQueueEntry> queueEntries = new ArrayList<>();
        queueEntries.add(BulkDeploymentQueueEntry.builder().id(1L).bulkEntryId(1L).deploymentId(new Identifier()).state(BulkDeploymentQueueEntry.QueryEntryState.WAITING).build());
        queueEntries.add(BulkDeploymentQueueEntry.builder().id(2L).bulkEntryId(2L).deploymentId(new Identifier()).state(BulkDeploymentQueueEntry.QueryEntryState.IN_PROGRESS).build());
        when(bulkDeploymentQueueRepository.findAll()).thenReturn(queueEntries);
        List<BulkDeploymentEntry> bulkEntries = new ArrayList<>();
        bulkEntries.add(BulkDeploymentEntry.builder().id(1L).type(APPLICATION).state(PENDING).created(true).build());
        bulkEntries.add(BulkDeploymentEntry.builder().id(2L).type(APPLICATION).state(PENDING).created(true).build());
        when(bulkDeploymentEntryRepository.findAll()).thenReturn(bulkEntries);

        BulkDeployment bulkDeployment = new BulkDeployment();
        bulkDeployment.getEntries().addAll(bulkDeploymentEntryRepository.findAll());
        bulkDeployment.setParallelDeploymentsLimit(1);
        when(bulkDeploymentRepository.findBulkIdByBulkEntryId(anyLong())).thenReturn(1L);
        when(bulkDeploymentRepository.findById(1L)).thenReturn(Optional.of(bulkDeployment));

        bulkDeploymentQueueService.handleQueue();
        BulkQueueDto details = bulkApplicationService.getQueueDetails(1L);

        assertEquals(1, details.getJobInQueue());
        assertEquals(1, details.getJobInProcess());
        assertEquals(1L, details.getJobInProcessId());
        assertEquals(1, details.getBulkJobInQueue());
        assertEquals(0, details.getJobDone());
    }

    @Test
    void shouldGetQueueDetailsGlobal() {
        List<BulkDeploymentQueueEntry> queueEntries = new ArrayList<>();
        queueEntries.add(BulkDeploymentQueueEntry.builder().id(1L).bulkEntryId(1L).deploymentId(new Identifier()).state(BulkDeploymentQueueEntry.QueryEntryState.WAITING).build());
        queueEntries.add(BulkDeploymentQueueEntry.builder().id(2L).bulkEntryId(2L).deploymentId(new Identifier()).state(BulkDeploymentQueueEntry.QueryEntryState.IN_PROGRESS).build());
        when(bulkDeploymentQueueRepository.findAll()).thenReturn(queueEntries);
        List<BulkDeploymentEntry> bulkEntries = new ArrayList<>();
        bulkEntries.add(BulkDeploymentEntry.builder().id(1L).type(APPLICATION).state(PENDING).created(true).build());
        bulkEntries.add(BulkDeploymentEntry.builder().id(2L).type(APPLICATION).state(PENDING).created(true).build());
        bulkEntries.add(BulkDeploymentEntry.builder().id(3L).type(APPLICATION).state(PENDING).created(true).build());
        when(bulkDeploymentEntryRepository.findAll()).thenReturn(bulkEntries);

        BulkDeployment bulkDeployment = new BulkDeployment();
        bulkDeployment.getEntries().addAll(bulkDeploymentEntryRepository.findAll());
        bulkDeployment.setParallelDeploymentsLimit(1);
        when(bulkDeploymentRepository.findBulkIdByBulkEntryId(anyLong())).thenReturn(1L);
        when(bulkDeploymentRepository.findById(1L)).thenReturn(Optional.of(bulkDeployment));

        bulkDeploymentQueueService.handleQueue();
        BulkQueueDto details = bulkApplicationService.getQueueDetails(1L);

        assertEquals(1, details.getJobInQueue());
        assertEquals(1, details.getJobInProcess());
        assertEquals(1L, details.getJobInProcessId());
        assertEquals(1, details.getBulkJobInQueue());
        assertEquals(1, details.getJobDone());
    }

    private static UserInfoDto testUser() {
        UserInfoDto testUser = new UserInfoDto();
        testUser.setId(1L);
        testUser.setUsername("username");
        return testUser;
    }

    @Test
    void shouldValidateDomainsList() {
        when(domainService.existsDomain("d1")).thenReturn(true);
        when(domainService.existsDomain("d2")).thenReturn(false);

        assertFalse(bulkApplicationService.validateDomainsList(Set.of("d1", "d2")));
        assertTrue(bulkApplicationService.validateDomainsList(Set.of("d1")));
    }

    @Test
    void handleBulkDeploymentShouldThrowWhenApplicationDoesNotExist() {
        when(applicationBaseService.exists(TEST_APP_NAME)).thenReturn(false);

        UserInfoDto user = testUser();
        assertThrows(IllegalArgumentException.class, () ->
                bulkApplicationService.handleBulkDeployment(TEST_APP_NAME, List.of(), user, 1));
    }

    @Test
    void shouldHandleBulkDeploymentWithOmittedVersionUsingLatestActiveVersion() {
        CsvApplication csvApplication = new CsvApplication("domain1", "testAppInstance", null, null);
        Domain domain = new Domain(1L, "domain1", "domain1");
        Domain global = new Domain(0L, "GLOBAL", "GLOBAL");
        ApplicationBase applicationBase = new ApplicationBase(110L, TEST_APP_NAME);
        when(applicationBaseService.exists(TEST_APP_NAME)).thenReturn(true);
        when(applicationBaseService.findByName(TEST_APP_NAME)).thenReturn(applicationBase);
        Application application = new Application(1L, TEST_APP_NAME, "latestActiveVersion");
        application.setAppConfigurationSpec(new AppConfigurationSpec());
        when(applicationService.findApplicationLatestActiveVersion(TEST_APP_NAME)).thenReturn(Optional.of(application));
        when(domainService.findDomain(anyString())).thenReturn(Optional.of(domain));
        when(domainService.getGlobalDomain()).thenReturn(Optional.of(global));
        when(applicationInstanceService.isNameAvailableInDomain(anyString(), any())).thenReturn(true);
        AppInstance appInstance = new AppInstance(application, domain, "testAppInstance", false);
        appInstance.setId(100L);
        when(applicationInstanceService.create(any(Domain.class), any(Application.class), anyString(), anyBoolean())).thenReturn(appInstance);
        when(bulkDeploymentEntryRepository.save(any(BulkDeploymentEntry.class))).then(AdditionalAnswers.returnsFirstArg());
        when(bulkDeploymentRepository.save(any(BulkDeployment.class))).thenReturn(new BulkDeployment());
        User user = new User("Test");
        user.setId(1L);
        when(userService.findById(any())).thenReturn(Optional.of(user));

        bulkApplicationService.handleBulkDeployment(TEST_APP_NAME, List.of(csvApplication), testUser(), 2);

        // the latest ACTIVE version was used instead of the missing version lookup
        verify(applicationService).findApplicationLatestActiveVersion(TEST_APP_NAME);
        verify(applicationService, times(0)).findApplication(anyString(), anyString());
        verify(appLifecycleManager).initApplicationDeployment(any());
    }

    @Test
    void shouldFailBulkEntryWhenVersionOmittedAndNoActiveVersionExists() {
        CsvApplication csvApplication = new CsvApplication("domain1", "testAppInstance", null, null);
        ApplicationBase applicationBase = new ApplicationBase(110L, TEST_APP_NAME);
        when(applicationBaseService.exists(TEST_APP_NAME)).thenReturn(true);
        when(applicationBaseService.findByName(TEST_APP_NAME)).thenReturn(applicationBase);
        when(applicationService.findApplicationLatestActiveVersion(TEST_APP_NAME)).thenReturn(Optional.empty());
        when(domainService.findDomain(anyString())).thenReturn(Optional.of(new Domain(1L, "domain1", "domain1")));
        when(bulkDeploymentRepository.save(any(BulkDeployment.class))).thenAnswer(invocation -> {
            BulkDeployment saved = invocation.getArgument(0);
            saved.setId(1L);
            return saved;
        });
        User user = new User("Test");
        user.setId(1L);
        when(userService.findById(any())).thenReturn(Optional.of(user));

        ArgumentCaptor<BulkDeployment> bulkCaptor = ArgumentCaptor.forClass(BulkDeployment.class);
        bulkApplicationService.handleBulkDeployment(TEST_APP_NAME, List.of(csvApplication), testUser(), 2);

        // no deployment was initialized and the entry was marked as FAILED
        verify(appLifecycleManager, times(0)).initApplicationDeployment(any());
        verify(bulkDeploymentRepository, times(2)).save(bulkCaptor.capture());
        BulkDeployment savedBulk = bulkCaptor.getValue();
        assertEquals(1, savedBulk.getEntries().size());
        assertEquals(BulkDeploymentState.FAILED, savedBulk.getEntries().getFirst().getState());
    }

    @Test
    void shouldHandleBulkDeploymentWithEmptyVersionUsingLatestActiveVersion() {
        CsvApplication csvApplication = new CsvApplication("domain1", "testAppInstance", "", null);
        when(applicationBaseService.exists(TEST_APP_NAME)).thenReturn(true);
        when(applicationBaseService.findByName(TEST_APP_NAME)).thenReturn(new ApplicationBase(110L, TEST_APP_NAME));
        when(applicationService.findApplicationLatestActiveVersion(TEST_APP_NAME)).thenReturn(Optional.empty());
        when(bulkDeploymentRepository.save(any(BulkDeployment.class))).thenAnswer(invocation -> {
            BulkDeployment saved = invocation.getArgument(0);
            saved.setId(1L);
            return saved;
        });
        User user = new User("Test");
        user.setId(1L);
        when(userService.findById(any())).thenReturn(Optional.of(user));

        bulkApplicationService.handleBulkDeployment(TEST_APP_NAME, List.of(csvApplication), testUser(), 2);

        // an empty (whitespace-only) version column is treated as omitted
        verify(applicationService).findApplicationLatestActiveVersion(TEST_APP_NAME);
        verify(applicationService, times(0)).findApplication(anyString(), anyString());
    }

    @Test
    void getBulkEntryShouldDelegateToRepository() {
        BulkDeploymentEntry entry = BulkDeploymentEntry.builder().id(12L).build();
        when(bulkDeploymentEntryRepository.findById(12L)).thenReturn(Optional.of(entry));

        Optional<BulkDeploymentEntry> result = bulkApplicationService.getBulkEntry(12L);

        assertTrue(result.isPresent());
        assertEquals(12L, result.get().getId());
    }

    @Test
    void updateStateShouldThrowWhenBulkIsMissing() {
        when(bulkDeploymentRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(MissingElementException.class, () -> bulkApplicationService.updateState(99L));
    }

    @Test
    void setBulkEntryToProcessingShouldUpdateStateAndProcessingTime() {
        BulkDeploymentEntry entry = BulkDeploymentEntry.builder().id(88L).state(PENDING).details(new java.util.HashMap<>()).build();
        when(bulkDeploymentEntryRepository.findById(88L)).thenReturn(Optional.of(entry));

        bulkApplicationService.setBulkEntryToProcessing(88L);

        verify(bulkDeploymentEntryRepository).save(entry);
        assertEquals(BulkDeploymentState.PROCESSING, entry.getState());
        assertTrue(entry.getDetails().containsKey("START_PROCESSING_TIME"));
    }

    @Test
    void setBulkEntryToProcessingShouldDoNothingForMissingEntry() {
        when(bulkDeploymentEntryRepository.findById(89L)).thenReturn(Optional.empty());

        bulkApplicationService.setBulkEntryToProcessing(89L);

        verify(bulkDeploymentEntryRepository, times(0)).save(any(BulkDeploymentEntry.class));
    }

}
