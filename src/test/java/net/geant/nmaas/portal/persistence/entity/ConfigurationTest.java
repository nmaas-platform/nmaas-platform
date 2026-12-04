package net.geant.nmaas.portal.persistence.entity;

import net.geant.nmaas.api.dto.portal.api.ConfigurationDto;
import net.geant.nmaas.portal.domain.converters.ConfigurationConverter;
import org.assertj.core.util.Lists;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigurationTest {

    @Test
    void shouldCreateConfigurationWithEmailList() {
        List<String> emails = Lists.newArrayList("admin@email.com", "user@email.com");
        Configuration configuration = Configuration.builder()
                .maintenance(true)
                .ssoLoginAllowed(true)
                .defaultLanguage("en")
                .testInstance(true)
                .sendAppInstanceFailureEmails(true)
                .appInstanceFailureEmails(String.join(";", emails))
                .registrationDomainSelectionEnabled(true)
                .bulkDomainsAllowForSsoAccounts(false)
                .bulkDomainsSendEmailForNewAccounts(false)
                .enableCustomLandingPage(true)
                .enableCustomAboutPage(true)
                .build();
        assertEquals(2, configuration.getAppInstanceFailureEmailList().size());
        assertTrue(configuration.isEnableCustomLandingPage());
        assertTrue(configuration.isEnableCustomAboutPage());
    }

    @Test
    void bareModelMapperShouldMapBetweenConfigurationAndConfigurationDto() {
        ModelMapper mm = new ModelMapper();
        mm.addConverter(new ConfigurationConverter());
        List<String> emails = Lists.newArrayList("admin@email.com", "user@email.com");
        Configuration configuration = Configuration.builder()
                .maintenance(true)
                .ssoLoginAllowed(true)
                .defaultLanguage("en")
                .testInstance(true)
                .sendAppInstanceFailureEmails(true)
                .appInstanceFailureEmails(String.join(";", emails))
                .registrationDomainSelectionEnabled(true)
                .bulkDomainsAllowForSsoAccounts(false)
                .bulkDomainsSendEmailForNewAccounts(false)
                .defaultDomainForSsoUsers(new Domain(10L))
                .enableCustomLandingPage(true)
                .enableCustomAboutPage(true)
                .build();

        ConfigurationDto configurationDto = mm.map(configuration, ConfigurationDto.class);
        assertEquals(2, configurationDto.getAppInstanceFailureEmailList().size());
        assertEquals(10L, configurationDto.getDefaultDomainForExternalUsers());
        assertTrue(configurationDto.isEnableCustomLandingPage());
        assertTrue(configurationDto.isEnableCustomAboutPage());

        Configuration conf2 = mm.map(configurationDto, Configuration.class);
        assertEquals(2, conf2.getAppInstanceFailureEmailList().size());
        assertNull(conf2.getDefaultDomainForSsoUsers());
        assertTrue(conf2.isEnableCustomLandingPage());
        assertTrue(conf2.isEnableCustomAboutPage());
    }

}
