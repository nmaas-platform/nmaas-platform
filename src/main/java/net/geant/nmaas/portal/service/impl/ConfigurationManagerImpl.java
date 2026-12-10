package net.geant.nmaas.portal.service.impl;

import lombok.RequiredArgsConstructor;
import net.geant.nmaas.api.dto.portal.api.ConfigurationDto;
import net.geant.nmaas.nmservice.deployment.bulks.BulkDeploymentJob;
import net.geant.nmaas.portal.exceptions.ConfigurationNotFoundException;
import net.geant.nmaas.portal.exceptions.OnlyOneConfigurationSupportedException;
import net.geant.nmaas.portal.persistence.entity.Configuration;
import net.geant.nmaas.portal.persistence.entity.InternationalizationSimple;
import net.geant.nmaas.portal.persistence.repositories.ConfigurationRepository;
import net.geant.nmaas.portal.persistence.repositories.DomainRepository;
import net.geant.nmaas.portal.persistence.repositories.InternationalizationSimpleRepository;
import net.geant.nmaas.portal.service.ConfigurationManager;
import net.geant.nmaas.scheduling.BulkDeploymentScheduleInit;
import net.geant.nmaas.scheduling.ScheduleManager;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Component;
import org.springframework.web.context.annotation.ApplicationScope;

import java.util.Optional;

@ApplicationScope
@RequiredArgsConstructor
@Component
public class ConfigurationManagerImpl implements ConfigurationManager {

    private static final int DEFAULT_USER_MCP_SERVERS_LIMIT = 5;

    private final ConfigurationRepository repository;
    private final InternationalizationSimpleRepository internationalizationRepository;
    private final ScheduleManager scheduleManager;
    private final BulkDeploymentJob bulkDeploymentJob;
    private final DomainRepository domainRepository;
    private final ModelMapper modelMapper;

    @Override
    public ConfigurationDto getConfiguration() {
        return modelMapper.map(this.loadSingleConfiguration(), ConfigurationDto.class);
    }

    @Override
    public Long setConfiguration(ConfigurationDto configurationDto) {
        if (repository.count() > 0) {
            throw new OnlyOneConfigurationSupportedException("Configuration already exists. It can be either removed or updated");
        }
        Configuration configuration = modelMapper.map(configurationDto, Configuration.class);
        if (configurationDto.getChatUserMcpServersLimit() == null) {
            configuration.setChatUserMcpServersLimit(DEFAULT_USER_MCP_SERVERS_LIMIT);
        }
        if (configurationDto.getDefaultDomainForExternalUsers() != null) {
            configuration.setDefaultDomainForSsoUsers(domainRepository.getReferenceById(configurationDto.getDefaultDomainForExternalUsers()));
        }
        repository.save(configuration);
        return configuration.getId();
    }

    @Override
    public void updateConfiguration(Long id, ConfigurationDto updatedConfiguration) {
        Optional<Configuration> configuration = repository.findById(id);
        if (configuration.isEmpty()) {
            throw new ConfigurationNotFoundException("Configuration with id " + id + " not found in repository");
        }
        Configuration configurationToUpdate = configuration.get();
        InternationalizationSimple internationalization = internationalizationRepository.findByLanguageOrderByIdDesc(updatedConfiguration.getDefaultLanguage())
                .orElseThrow(() -> new IllegalArgumentException("Language not found"));
        if (!internationalization.isEnabled()) {
            throw new IllegalStateException("Default language must be active");
        }
        if (!updatedConfiguration.getBulkDeploymentJobCron().equalsIgnoreCase(configurationToUpdate.getBulkDeploymentJobCron())) {
            // job needs to be recreated
            scheduleManager.deleteJob(BulkDeploymentScheduleInit.BULK_DEPLOYMENT_JOB);
            scheduleManager.createJob(bulkDeploymentJob, BulkDeploymentScheduleInit.BULK_DEPLOYMENT_JOB, updatedConfiguration.getBulkDeploymentJobCron());
        }
        Configuration configurationToSave = modelMapper.map(updatedConfiguration, Configuration.class);
        if (updatedConfiguration.getDefaultDomainForExternalUsers() != null) {
            configurationToSave.setDefaultDomainForSsoUsers(domainRepository.getReferenceById(updatedConfiguration.getDefaultDomainForExternalUsers()));
        }
        // clients that do not know the newer settings keep the stored values
        if (updatedConfiguration.getChatUserMcpServersLimit() == null) {
            configurationToSave.setChatUserMcpServersLimit(configurationToUpdate.getChatUserMcpServersLimit());
        }
        repository.save(configurationToSave);
    }

    @Override
    public boolean isChatEnabled() {
        if (repository.count() != 1) {
            return false;
        }
        return repository.findAll().getFirst().isChatEnabled();
    }

    @Override
    public boolean isUserMcpEnabled() {
        if (repository.count() != 1) {
            return false;
        }
        return repository.findAll().getFirst().isChatUserMcpEnabled();
    }

    @Override
    public int getUserMcpServersLimit() {
        if (repository.count() != 1) {
            return DEFAULT_USER_MCP_SERVERS_LIMIT;
        }
        Integer limit = repository.findAll().getFirst().getChatUserMcpServersLimit();
        if (limit == null) {
            return DEFAULT_USER_MCP_SERVERS_LIMIT;
        }
        return Math.max(0, limit);
    }

    private Configuration loadSingleConfiguration() {
        if (repository.count() > 1 || repository.count() == 0) {
            throw new IllegalStateException("Found " + repository.count() + " configurations instead of one");
        }
        return repository.findAll().getFirst();
    }
}
