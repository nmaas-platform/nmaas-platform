package net.geant.nmaas;

import net.geant.nmaas.api.dto.portal.api.ConfigurationDto;
import net.geant.nmaas.portal.exceptions.OnlyOneConfigurationSupportedException;
import net.geant.nmaas.portal.service.ApplicationService;
import net.geant.nmaas.portal.service.ConfigurationManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PortalConfigInitTest {

    private ConfigurationManager configurationManager;
    private ApplicationService applicationService;

    @BeforeEach
    void setup() {
        this.configurationManager = mock(ConfigurationManager.class);
        this.applicationService = mock(ApplicationService.class);
    }

    @Test
    void shouldSeedConfigurationWithCustomPagesEnabled() {
        PortalConfigInit portalConfigInit = portalConfigInit(true, true);

        portalConfigInit.afterPropertiesSet();

        ConfigurationDto seededConfiguration = captureSeededConfiguration();
        assertThat(seededConfiguration.isEnableCustomLandingPage()).isTrue();
        assertThat(seededConfiguration.isEnableCustomAboutPage()).isTrue();
    }

    @Test
    void shouldSeedConfigurationWithCustomPagesDisabled() {
        PortalConfigInit portalConfigInit = portalConfigInit(false, false);

        portalConfigInit.afterPropertiesSet();

        ConfigurationDto seededConfiguration = captureSeededConfiguration();
        assertThat(seededConfiguration.isEnableCustomLandingPage()).isFalse();
        assertThat(seededConfiguration.isEnableCustomAboutPage()).isFalse();
    }

    @Test
    void shouldSeedCustomLandingPageOnly() {
        PortalConfigInit portalConfigInit = portalConfigInit(true, false);

        portalConfigInit.afterPropertiesSet();

        ConfigurationDto seededConfiguration = captureSeededConfiguration();
        assertThat(seededConfiguration.isEnableCustomLandingPage()).isTrue();
        assertThat(seededConfiguration.isEnableCustomAboutPage()).isFalse();
    }

    @Test
    void shouldSeedRemainingConfigurationFields() {
        PortalConfigInit portalConfigInit = portalConfigInit(false, false);

        portalConfigInit.afterPropertiesSet();

        ConfigurationDto seededConfiguration = captureSeededConfiguration();
        assertThat(seededConfiguration.isMaintenance()).isFalse();
        assertThat(seededConfiguration.isSsoLoginAllowed()).isFalse();
        assertThat(seededConfiguration.getDefaultLanguage()).isEqualTo("en");
        assertThat(seededConfiguration.isShowChangelog()).isTrue();
        assertThat(seededConfiguration.isChatEnabled()).isFalse();
        assertThat(seededConfiguration.getLandingPageContent()).isEqualTo("<div>landing</div>");
        assertThat(seededConfiguration.getAboutPageContent()).isEqualTo("<div>about</div>");
        assertThat(seededConfiguration.getAppInstanceFailureEmailList())
                .containsExactly("admin1@nmaas.eu", "admin2@nmaas.eu");
    }

    @Test
    void shouldSeedDeploymentPrefixOfThreeLowercaseLetters() {
        PortalConfigInit portalConfigInit = portalConfigInit(false, false);

        portalConfigInit.afterPropertiesSet();

        ConfigurationDto seededConfiguration = captureSeededConfiguration();
        assertThat(seededConfiguration.getDeploymentPrefix())
                .matches("[a-z]{3}");
    }

    @Test
    void shouldSkipInitializationWhenConfigurationAlreadyExists() {
        when(configurationManager.setConfiguration(any(ConfigurationDto.class)))
                .thenThrow(new OnlyOneConfigurationSupportedException("Configuration already exists"));
        PortalConfigInit portalConfigInit = portalConfigInit(true, true);

        assertThatCode(portalConfigInit::afterPropertiesSet).doesNotThrowAnyException();

        verify(configurationManager).setConfiguration(any(ConfigurationDto.class));
    }

    private ConfigurationDto captureSeededConfiguration() {
        ArgumentCaptor<ConfigurationDto> configurationCaptor = ArgumentCaptor.forClass(ConfigurationDto.class);
        verify(configurationManager).setConfiguration(configurationCaptor.capture());
        return configurationCaptor.getValue();
    }

    private PortalConfigInit portalConfigInit(boolean enableCustomLandingPage, boolean enableCustomAboutPage) {
        return new PortalConfigInit(
                false,
                false,
                "en",
                false,
                false,
                "admin1@nmaas.eu;admin2@nmaas.eu",
                true,
                2,
                "0 */1 * * * ?",
                "0 */1 * * * ?",
                10,
                "<div>landing</div>",
                "<div>about</div>",
                true,
                false,
                enableCustomLandingPage,
                enableCustomAboutPage,
                configurationManager,
                applicationService);
    }

}
