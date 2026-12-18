package net.geant.nmaas.portal.service.impl;

import net.geant.nmaas.api.dto.applications.ApplicationBaseInfoDto;
import net.geant.nmaas.portal.api.exceptions.MissingElementException;
import net.geant.nmaas.portal.domain.converters.AppDescriptionConverter;
import net.geant.nmaas.portal.domain.converters.AppDescriptionInverseConverter;
import net.geant.nmaas.portal.domain.converters.TagConverter;
import net.geant.nmaas.portal.domain.converters.TagInverseConverter;
import net.geant.nmaas.portal.events.ApplicationActivatedEvent;
import net.geant.nmaas.portal.persistence.entity.AppDescription;
import net.geant.nmaas.portal.persistence.entity.ApplicationBase;
import net.geant.nmaas.portal.persistence.entity.ApplicationBaseS;
import net.geant.nmaas.portal.persistence.entity.ApplicationState;
import net.geant.nmaas.portal.persistence.entity.ApplicationVersion;
import net.geant.nmaas.portal.persistence.entity.Tag;
import net.geant.nmaas.portal.persistence.repositories.ApplicationBaseRepository;
import net.geant.nmaas.portal.persistence.repositories.TagRepository;
import net.geant.nmaas.portal.service.ApplicationBaseService;
import net.geant.nmaas.portal.service.ApplicationStatePerDomainService;
import net.geant.nmaas.portal.service.DomainService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.Conditions;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ApplicationBaseServiceTest {

    private final ApplicationBase applicationBase1 = new ApplicationBase("name");
    private final ApplicationBase applicationBase2 = new ApplicationBase(2L, "another");

    private final ApplicationBaseRepository appBaseRepo = mock(ApplicationBaseRepository.class);
    private final ApplicationStatePerDomainService applicationStatePerDomainService = mock(ApplicationStatePerDomainService.class);
    private final TagRepository tagRepo = mock(TagRepository.class);
    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);
    private final DomainService domainService = mock(DomainService.class);

    private final ModelMapper modelMapper = buildModelMapper();

    private static ModelMapper buildModelMapper() {
        ModelMapper modelMapper = new ModelMapper();
        modelMapper.getConfiguration().setPropertyCondition(Conditions.isNotNull());
        modelMapper.addConverter(new AppDescriptionConverter());
        modelMapper.addConverter(new AppDescriptionInverseConverter());
        modelMapper.addConverter(new TagConverter());
        modelMapper.addConverter(new TagInverseConverter());
        return modelMapper;
    }

    private ApplicationBaseService appBaseService;

    @BeforeEach
    void setup() {
        this.appBaseService = new ApplicationBaseServiceImpl(appBaseRepo, tagRepo, applicationStatePerDomainService, eventPublisher, domainService, modelMapper);
        applicationBase1.setDescriptions(Collections.singletonList(
                new AppDescription(11L, "en", "description", "full description")
        ));
        applicationBase2.setDescriptions(Collections.singletonList(
                new AppDescription(12L, "en", "description", "full description")
        ));
    }

    @Test
    void shouldCreateNewApplicationBase() {
        when(appBaseRepo.existsByName(applicationBase1.getName())).thenReturn(false);
        when(appBaseRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        ApplicationBase result = this.appBaseService.create(applicationBase1);

        verify(appBaseRepo, times(1)).save(any());
        assertEquals(applicationBase1.getName(), result.getName());
        assertThat(result.getVersions()).isEmpty();
    }

    @Test
    void shouldAddNewVersionDuringUpdate() {
        applicationBase2.setVersions(Set.of(new ApplicationVersion("1.2", ApplicationState.ACTIVE, 1L)));
        when(appBaseRepo.existsByName(applicationBase2.getName())).thenReturn(true);
        when(appBaseRepo.findByName(anyString())).thenReturn(Optional.of(applicationBase2));
        when(appBaseRepo.save(any())).thenAnswer(i -> i.getArgument(0));

        ApplicationBase result = this.appBaseService.update(applicationBase2);

        verify(appBaseRepo, times(1)).save(any());
        assertThat(result.getVersions()).hasSize(1);
        assertTrue(result.getVersions().stream().anyMatch(version -> version.getVersion().equals("1.2")));
    }

    @Test
    void shouldNotAddSameVersion() {
        applicationBase2.setVersions(Set.of(
                new ApplicationVersion("1.2", ApplicationState.ACTIVE, 1L)
        ));
        when(appBaseRepo.existsByName(applicationBase2.getName())).thenReturn(true);
        when(appBaseRepo.findByName(anyString())).thenReturn(Optional.of(applicationBase2));
        when(appBaseRepo.save(any())).thenAnswer(i -> i.getArgument(0));
        ApplicationBase result = this.appBaseService.update(applicationBase2);
        verify(appBaseRepo, times(1)).save(any());
        assertEquals(1, result.getVersions().size());
    }

    @Test
    void shouldUpdateApplicationBase() {
        this.appBaseService.update(applicationBase2);
        verify(appBaseRepo, times(1)).save(any());
    }

    @Test
    void shouldNotUpdateWhenNameIsEmpty() {
        ApplicationBase temp = new ApplicationBase(12L, "");
        assertThrows(IllegalArgumentException.class, () -> this.appBaseService.update(temp));
    }

    @Test
    void shouldNotUpdateWhenNameContainsIllegalCharacters() {
        ApplicationBase temp = new ApplicationBase(12L, "%^&!@#");
        assertThrows(IllegalArgumentException.class, () -> this.appBaseService.update(temp));
    }

    @Test
    void shouldNotUpdateWhenDescriptionsAreEmpty() {
        applicationBase2.setDescriptions(Collections.emptyList());
        assertThrows(IllegalArgumentException.class, () -> this.appBaseService.update(applicationBase2));
    }

    @Test
    void shouldUpdateApplicationVersionState() {
        this.applicationBase1.setVersions(Set.of(
                new ApplicationVersion("1.2", ApplicationState.ACTIVE, 1L)
        ));
        when(appBaseRepo.findByName(anyString())).thenReturn(Optional.of(applicationBase1));
        this.appBaseService.updateApplicationVersionState(applicationBase1.getName(), "1.2", ApplicationState.DELETED);
        verify(appBaseRepo, times(1)).save(any());
        verifyNoInteractions(eventPublisher);
    }

    @Test
    void shouldUpdateApplicationVersionStateToActive() {
        this.applicationBase1.setVersions(Set.of(
                new ApplicationVersion("1.2", ApplicationState.NEW, 1L)
        ));
        when(appBaseRepo.findByName(anyString())).thenReturn(Optional.of(applicationBase1));
        this.appBaseService.updateApplicationVersionState(applicationBase1.getName(), "1.2", ApplicationState.ACTIVE);
        verify(appBaseRepo, times(1)).save(any());
        verify(eventPublisher).publishEvent(any(ApplicationActivatedEvent.class));
    }

    @Test
    void shouldFindAll() {
        when(appBaseRepo.findAll()).thenReturn(Collections.singletonList(applicationBase1));
        assertEquals(1, appBaseService.findAll().size());
    }

    @Test
    void shouldGetBaseApp() {
        when(appBaseRepo.findById(anyLong())).thenReturn(Optional.of(applicationBase1));
        ApplicationBase result = appBaseService.getBaseApp(1L);
        assertEquals(applicationBase1.getName(), result.getName());
    }

    @Test
    void shouldNotGetBaseAppWhenNotExist() {
        when(appBaseRepo.findById(anyLong())).thenReturn(Optional.empty());
        assertThrows(MissingElementException.class, () -> appBaseService.getBaseApp(1L));
    }

    @Test
    void shouldReturnAppActive() {
        applicationBase1.setVersions(Set.of(
                new ApplicationVersion("1.2", ApplicationState.ACTIVE, 1L),
                new ApplicationVersion("1.1", ApplicationState.DISABLED, 2L)
        ));
        assertTrue(appBaseService.isAppActive(applicationBase1));
    }

    @Test
    void shouldFindAllActiveAppsSmallSortedCaseInsensitivelyByName() {
        List<ApplicationBaseS> allSmall = Arrays.asList(
                appSmall(3L, "zabbix"),
                appSmall(1L, "Bind"),
                appSmall(2L, "ansible"),
                appSmall(4L, "Apache"));
        when(appBaseRepo.findAllSmall()).thenReturn(allSmall);

        List<ApplicationBaseInfoDto> result = appBaseService.findAllActiveAppsSmall();

        assertThat(result)
                .extracting(ApplicationBaseInfoDto::getName)
                .containsExactly("ansible", "Apache", "Bind", "zabbix");
    }

    @Test
    void shouldFindAllActiveAppsSmallSortedWhenNamesDifferOnlyByCase() {
        List<ApplicationBaseS> allSmall = Arrays.asList(
                appSmall(2L, "portal"),
                appSmall(1L, "Portal"));
        when(appBaseRepo.findAllSmall()).thenReturn(allSmall);

        List<ApplicationBaseInfoDto> result = appBaseService.findAllActiveAppsSmall();

        assertThat(result)
                .extracting(ApplicationBaseInfoDto::getName)
                .containsExactlyInAnyOrder("portal", "Portal");
        assertThat(String.CASE_INSENSITIVE_ORDER.compare(result.get(0).getName(), result.get(1).getName())).isLessThanOrEqualTo(0);
    }

    @Test
    void shouldFindAllActiveAppsSmallEmptyWhenNoApps() {
        when(appBaseRepo.findAllSmall()).thenReturn(Collections.emptyList());

        assertThat(appBaseService.findAllActiveAppsSmall()).isEmpty();
    }

    private ApplicationBaseS appSmall(Long id, String name) {
        return new ApplicationBaseS() {
            @Override
            public Long getId() {
                return id;
            }

            @Override
            public String getName() {
                return name;
            }

            @Override
            public List<AppDescription> getDescriptions() {
                return Collections.singletonList(new AppDescription(id, "en", "description", "full description"));
            }

            @Override
            public Set<Tag> getTags() {
                return Collections.emptySet();
            }
        };
    }

    @Test
    void shouldFindByName() {
        when(appBaseRepo.findByName(applicationBase1.getName())).thenReturn(Optional.of(applicationBase1));
        ApplicationBase result = appBaseService.findByName(applicationBase1.getName());
        assertEquals(applicationBase1.getName(), result.getName());
    }

    @Test
    void shouldNotFindByNameWhenAppNotExists() {
        String name = applicationBase1.getName();
        when(appBaseRepo.findByName(name)).thenReturn(Optional.empty());
        assertThrows(MissingElementException.class, () -> appBaseService.findByName(name));
    }

}
