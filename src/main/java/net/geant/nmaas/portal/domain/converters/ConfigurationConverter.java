package net.geant.nmaas.portal.domain.converters;

import net.geant.nmaas.api.dto.portal.api.ConfigurationDto;
import net.geant.nmaas.portal.persistence.entity.Configuration;
import net.geant.nmaas.portal.persistence.entity.Domain;
import org.modelmapper.AbstractConverter;

public class ConfigurationConverter extends AbstractConverter<Configuration, ConfigurationDto> {

    @Override
    protected ConfigurationDto convert(Configuration source) {
        return ConfigurationDto.builder()
                .id(source.getId())
                .maintenance(source.isMaintenance())
                .ssoLoginAllowed(source.isSsoLoginAllowed())
                .defaultLanguage(source.getDefaultLanguage())
                .testInstance(source.isTestInstance())
                .sendAppInstanceFailureEmails(source.isSendAppInstanceFailureEmails())
                .appInstanceFailureEmailList(source.getAppInstanceFailureEmailList())
                .registrationDomainSelectionEnabled(source.isRegistrationDomainSelectionEnabled())
                .bulkDomainsAllowForSsoAccounts(source.isBulkDomainsAllowForSsoAccounts())
                .bulkDomainsSendEmailForNewAccounts(source.isBulkDomainsSendEmailForNewAccounts())
                .bulkDeploymentJobCron(source.getBulkDeploymentJobCron())
                .parallelDeploymentsLimit(source.getParallelDeploymentsLimit())
                .bulkDeploymentQueueRefresh(source.getBulkDeploymentQueueRefresh())
                .bulkDeploymentTimeThreshold(source.getBulkDeploymentTimeThreshold())
                .deploymentPrefix(source.getDeploymentPrefix())
                .healthCheckJobCron(source.getHealthCheckJobCron())
                .defaultDomainForExternalUsers(convertDomain(source.getDefaultDomainForSsoUsers()))
                .appInstanceNameLengthLimit(source.getAppInstanceNameLengthLimit())
                .landingPageContent(source.getLandingPageContent())
                .aboutPageContent(source.getAboutPageContent())
                .showChangelog(source.isShowChangelog())
                .chatEnabled(source.isChatEnabled())
                .enableCustomLandingPage(source.isEnableCustomLandingPage())
                .enableCustomAboutPage(source.isEnableCustomAboutPage())
                .build();
    }

    private Long convertDomain(Domain domain) {
        return domain != null ? domain.getId() : null;
    }

}
