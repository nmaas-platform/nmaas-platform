package net.geant.nmaas.portal.service;

import net.geant.nmaas.api.dto.portal.api.ConfigurationDto;

public interface ConfigurationManager {

    Long setConfiguration(ConfigurationDto configuration);

    ConfigurationDto getConfiguration();

    void updateConfiguration(Long id, ConfigurationDto updatedConfiguration);

    boolean isChatEnabled();

    boolean isUserMcpEnabled();

    int getUserMcpServersLimit();

}
