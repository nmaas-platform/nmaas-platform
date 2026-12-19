package net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes;

import net.geant.nmaas.api.dto.applications.ServiceAccessMethodTypeDto;
import net.geant.nmaas.gitlab.GitLabManager;
import net.geant.nmaas.kubernetes.JanitorException;
import net.geant.nmaas.kubernetes.KubernetesApiJanitorService;
import net.geant.nmaas.kubernetes.KubernetesClusterIngressManager;
import net.geant.nmaas.kubernetes.remote.RemoteClusterManagementService;
import net.geant.nmaas.kubernetes.remote.RemoteClusterMonitoringService;
import net.geant.nmaas.kubernetes.remote.entities.IngressControllerConfigOption;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.components.cluster.DefaultKClusterValidator;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.components.cluster.DefaultKServiceOperationsManager;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.components.cluster.KClusterCheckException;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.components.helm.HelmChartIngressVariable;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.components.helm.HelmKServiceManager;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.components.ingress.DefaultIngressControllerManager;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.components.ingress.DefaultIngressResourceManager;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.entities.KubernetesChart;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.entities.KubernetesNmServiceInfo;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.entities.KubernetesTemplate;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.entities.ParameterType;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.entities.ServiceAccessMethod;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.entities.ServiceAccessMethodType;
import net.geant.nmaas.nmservice.deployment.containerorchestrators.kubernetes.entities.ServiceStorageVolumeType;
import net.geant.nmaas.nmservice.deployment.exceptions.ContainerOrchestratorInternalErrorException;
import net.geant.nmaas.nmservice.deployment.exceptions.ServiceRequestVerificationException;
import net.geant.nmaas.orchestration.AppUiAccessDetails;
import net.geant.nmaas.orchestration.Identifier;
import net.geant.nmaas.orchestration.entities.AppAccessMethod;
import net.geant.nmaas.orchestration.entities.AppAccessMethod.ConditionType;
import net.geant.nmaas.orchestration.entities.AppDeployment;
import net.geant.nmaas.orchestration.entities.AppDeploymentEnv;
import net.geant.nmaas.orchestration.entities.AppDeploymentSpec;
import net.geant.nmaas.orchestration.entities.AppStorageVolume;
import net.geant.nmaas.portal.service.VariableService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class KubernetesManagerTest {

    private final KubernetesRepositoryManager repositoryManager = mock(KubernetesRepositoryManager.class);
    private final KubernetesDeploymentParametersProvider deploymentParametersProvider = mock(KubernetesDeploymentParametersProvider.class);
    private final DefaultKClusterValidator clusterValidator = mock(DefaultKClusterValidator.class);
    private final KServiceLifecycleManager serviceLifecycleManager = mock(HelmKServiceManager.class);
    private final KServiceOperationsManager serviceOperationsManager = mock(DefaultKServiceOperationsManager.class);
    private final IngressControllerManager ingressControllerManager = mock(DefaultIngressControllerManager.class);
    private final IngressResourceManager ingressResourceManager = mock(DefaultIngressResourceManager.class);
    private final KubernetesClusterIngressManager ingressManager = mock(KubernetesClusterIngressManager.class);
    private final GitLabManager gitLabManager = mock(GitLabManager.class);
    private final KubernetesApiJanitorService kubernetesApiJanitorService = mock(KubernetesApiJanitorService.class);
    private final RemoteClusterManagementService remoteClusterManager = mock(RemoteClusterManagementService.class);
    private final RemoteClusterMonitoringService remoteClusterMonitor = mock(RemoteClusterMonitoringService.class);
    private final KubernetesDeploymentRemoteClusterParametersProvider remoteClusterParametersProvider = mock(KubernetesDeploymentRemoteClusterParametersProvider.class);
    private final VariableService variableService = mock(VariableService.class);

    private static final Identifier DEPLOYMENT_ID = Identifier.newInstance("deploymentId");

    private final KubernetesManager manager = new KubernetesManager(
            repositoryManager,
            deploymentParametersProvider,
            remoteClusterParametersProvider,
            clusterValidator,
            serviceLifecycleManager,
            serviceOperationsManager,
            ingressControllerManager,
            ingressResourceManager,
            ingressManager,
            gitLabManager,
            kubernetesApiJanitorService,
            remoteClusterManager,
            remoteClusterMonitor,
            variableService
    );

    @BeforeEach
    void setup() {
        Map<String, String> parametersMap = getParametersMap();
        when(deploymentParametersProvider.deploymentParameters(any())).thenReturn(parametersMap);

        KubernetesNmServiceInfo service = new KubernetesNmServiceInfo();
        service.setDomain("domain");
        service.setDeploymentName("DeploymentName");
        service.setDescriptiveDeploymentId(Identifier.newInstance("deploymentId"));
        Set<ServiceAccessMethod> accessMethods = new HashSet<>();
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.DEFAULT, "Default", null, "Web", null));
        accessMethods.add(
                ServiceAccessMethod.builder()
                        .type(ServiceAccessMethodType.EXTERNAL)
                        .name("web-service")
                        .url(null)
                        .protocol("Web")
                        .condition("ws.enabled")
                        .enabled(true)
                        .build()
        );
        accessMethods.add(
                ServiceAccessMethod.builder()
                        .type(ServiceAccessMethodType.EXTERNAL)
                        .name("web-service-conditional-1")
                        .url(null)
                        .protocol("Web")
                        .condition("ws1.enabled")
                        .enabled(true)
                        .build()
        );
        accessMethods.add(
                ServiceAccessMethod.builder()
                        .type(ServiceAccessMethodType.EXTERNAL)
                        .name("web-service-conditional-2")
                        .url(null)
                        .protocol("Web")
                        .condition("ws2.enabled")
                        .enabled(true)
                        .build()
        );
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.INTERNAL, "ssh-service", null, "SSH", null));
        Map<HelmChartIngressVariable, String> sshAccessDeploymentParameters = new EnumMap<>(HelmChartIngressVariable.class);
        sshAccessDeploymentParameters.put(HelmChartIngressVariable.K8S_SERVICE_PORT, "22");
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.INTERNAL, "ssh-service-with-port", null, "SSH", sshAccessDeploymentParameters));
        Map<HelmChartIngressVariable, String> sshAccessUserDeploymentParameters = new EnumMap<>(HelmChartIngressVariable.class);
        sshAccessUserDeploymentParameters.put(HelmChartIngressVariable.ACCESS_USER, "testUser");
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.INTERNAL, "ssh-service-with-access-user", null, "SSH", sshAccessUserDeploymentParameters));
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.PUBLIC, "public-service", null, "Public", null));
        Map<HelmChartIngressVariable, String> dataAccessUserDeploymentParameters = new EnumMap<>(HelmChartIngressVariable.class);
        dataAccessUserDeploymentParameters.put(HelmChartIngressVariable.ACCESS_USER, "testUser");
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.INTERNAL, "data-service-with-access-user", null, "DATA", dataAccessUserDeploymentParameters));
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.PUBLIC, "public-service", null, "Public", null));
        Map<HelmChartIngressVariable, String> dataAccessDeploymentParameters = new EnumMap<>(HelmChartIngressVariable.class);
        dataAccessDeploymentParameters.put(HelmChartIngressVariable.K8S_SERVICE_SUFFIX, "component1");
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.INTERNAL, "data-service", null, "DATA", dataAccessDeploymentParameters));
        service.setAccessMethods(accessMethods);
        service.setKubernetesTemplate(new KubernetesTemplate(new KubernetesChart(null, null), null, "subcomponent"));
        Map<String, String> additionalParameters = new HashMap<>();
        additionalParameters.put("ws1.enabled", "True");
        additionalParameters.put("ws2.enabled", "FALSE");
        service.setAdditionalParameters(additionalParameters);
        when(repositoryManager.loadService(any())).thenReturn(service);
    }

    private static Map<String, String> getParametersMap() {
        Map<String, String> parametersMap = new HashMap<>();
        parametersMap.put(ParameterType.SMTP_HOSTNAME.name(), "hostname");
        parametersMap.put(ParameterType.SMTP_PORT.name(), "5");
        parametersMap.put(ParameterType.SMTP_USERNAME.name(), "username");
        parametersMap.put(ParameterType.SMTP_PASSWORD.name(), "password");
        parametersMap.put(ParameterType.SMTP_HOST_WITH_PORT.name(), "host:port");
        parametersMap.put(ParameterType.SMTP_FROM_DEFAULT_DOMAIN.name(), "@fromdomain");
        parametersMap.put(ParameterType.BASE_URL.name(), "extBaseUrl");
        parametersMap.put(ParameterType.DOMAIN_CODENAME.name(), "domain");
        parametersMap.put(ParameterType.RELEASE_NAME.name(), "descriptiveDeploymentId");
        parametersMap.put(ParameterType.APP_INSTANCE_NAME.name(), "appInstanceName");
        return parametersMap;
    }

    @Test
    void shouldRemoveRedundantParametersFromServiceDeployParameters() {
        KubernetesNmServiceInfo service = new KubernetesNmServiceInfo();
        Map<String, String> additionalParameters = new HashMap<>();
        additionalParameters.put("key1", "value1");
        additionalParameters.put("key2", "value2");
        additionalParameters.put("%RANDOM_STRING_8%", "random-value");
        additionalParameters.put("accessmethods.public.method", "public-access");
        service.setAdditionalParameters(additionalParameters);
        when(repositoryManager.loadService(any())).thenReturn(service);

        Map<String, String> result = manager.serviceDeployParameters(DEPLOYMENT_ID);

        assertEquals(2, result.size());
        assertTrue(result.containsKey("key1"));
        assertTrue(result.containsKey("key2"));
        assertFalse(result.containsKey("%RANDOM_STRING_8%"));
        assertFalse(result.containsKey("accessmethods.public.method"));
    }

    @Test
    void shouldVerifyDeploymentWithEmptyAppDeployment() {
        ServiceRequestVerificationException thrown = assertThrows(ServiceRequestVerificationException.class,
            () -> manager.verifyDeploymentEnvironmentSupportAndBuildNmServiceInfo(DEPLOYMENT_ID, null, null));
        assertTrue(thrown.getMessage().contains("App deployment cannot be null"));
    }

    @Test
    void shouldVerifyDeploymentWithEmptyAppDeploymentSpec() {
        AppDeployment appDeployment = new AppDeployment();
        ServiceRequestVerificationException thrown = assertThrows(ServiceRequestVerificationException.class,
            () -> manager.verifyDeploymentEnvironmentSupportAndBuildNmServiceInfo(DEPLOYMENT_ID, appDeployment, null));
        assertTrue(thrown.getMessage().contains("App deployment spec cannot be null"));
    }

    @Test
    void shouldVerifyDeploymentWithNotSupportedEnv() {
        AppDeployment appDeployment = new AppDeployment();
        AppDeploymentSpec spec = AppDeploymentSpec.builder().supportedDeploymentEnvironments(Collections.emptyList()).build();
        ServiceRequestVerificationException thrown = assertThrows(ServiceRequestVerificationException.class,
            () -> manager.verifyDeploymentEnvironmentSupportAndBuildNmServiceInfo(DEPLOYMENT_ID, appDeployment, spec));
        assertTrue(thrown.getMessage().contains("Service deployment not possible with currently used container orchestrator"));
    }

    @Test
    void shouldVerifyDeploymentWithNoKubernetesTemplate() {
        AppDeployment appDeployment = new AppDeployment();
        AppDeploymentSpec spec = AppDeploymentSpec.builder().supportedDeploymentEnvironments(Collections.singletonList(AppDeploymentEnv.KUBERNETES)).build();
        ServiceRequestVerificationException thrown = assertThrows(ServiceRequestVerificationException.class,
            () -> manager.verifyDeploymentEnvironmentSupportAndBuildNmServiceInfo(DEPLOYMENT_ID, appDeployment, spec));
        assertTrue(thrown.getMessage().contains("Kubernetes template cannot be null"));
    }

    @Test
    void shouldVerifyDeploymentWithNoServiceAccessMethods() {
        AppDeployment appDeployment = new AppDeployment();
        AppDeploymentSpec spec = AppDeploymentSpec.builder()
                .supportedDeploymentEnvironments(Collections.singletonList(AppDeploymentEnv.KUBERNETES))
                .kubernetesTemplate(new KubernetesTemplate())
                .storageVolumes(Set.of(new AppStorageVolume(ServiceStorageVolumeType.MAIN, 2, null)))
                .build();
        ServiceRequestVerificationException thrown = assertThrows(ServiceRequestVerificationException.class,
            () -> manager.verifyDeploymentEnvironmentSupportAndBuildNmServiceInfo(DEPLOYMENT_ID, appDeployment, spec));
        assertTrue(thrown.getMessage().contains("Service access methods cannot be null"));
    }

    @Test
    void shouldVerifyDeploymentAndCreateServiceInfo() {
        AppDeployment deployment = AppDeployment.builder().deploymentId(DEPLOYMENT_ID).deploymentName("deploymentName").build();
        AppDeploymentSpec spec = AppDeploymentSpec.builder()
                .supportedDeploymentEnvironments(Collections.singletonList(AppDeploymentEnv.KUBERNETES))
                .kubernetesTemplate(new KubernetesTemplate("chartName", "chartVersion", null))
                .storageVolumes(Set.of(new AppStorageVolume(ServiceStorageVolumeType.MAIN, 2, null)))
                .accessMethods(Set.of(
                        AppAccessMethod.builder()
                                .type(ServiceAccessMethodType.EXTERNAL).name("name").tag("tag").conditionType(ConditionType.NONE).condition("redundant")
                                .build()))
                .build();
        ArgumentCaptor<KubernetesNmServiceInfo> serviceInfo = ArgumentCaptor.forClass(KubernetesNmServiceInfo.class);

        manager.verifyDeploymentEnvironmentSupportAndBuildNmServiceInfo(DEPLOYMENT_ID, deployment, spec);
        verify(repositoryManager, times(1)).storeService(serviceInfo.capture());
        assertEquals(DEPLOYMENT_ID, serviceInfo.getValue().getDeploymentId());
        assertEquals("deploymentName", serviceInfo.getValue().getDeploymentName());
        assertEquals("chartName", serviceInfo.getValue().getKubernetesTemplate().getChart().getName());
        Optional<ServiceAccessMethod> accessMethod = serviceInfo.getValue().getAccessMethods().stream().findFirst();
        assertTrue(accessMethod.isPresent());
        assertTrue(accessMethod.get().isOfType(ServiceAccessMethodType.EXTERNAL));
        assertEquals("tag", accessMethod.get().getName());
        assertNull(accessMethod.get().getUrl());
        assertNull(accessMethod.get().getCondition());
        assertTrue(accessMethod.get().isEnabled());
        assertNotNull(serviceInfo.getValue().getAdditionalParameters());
        assertTrue(serviceInfo.getValue().getAdditionalParameters().isEmpty());
    }

    @Test
    void shouldVerifyDeploymentAndCreateServiceInfoWithAdditionalParameters() {
        AppDeployment deployment = AppDeployment.builder()
                .deploymentId(DEPLOYMENT_ID)
                .descriptiveDeploymentId(Identifier.newInstance("descriptiveDeploymentId"))
                .domain("domain")
                .deploymentName("appInstanceName")
                .build();
        AppDeploymentSpec spec = AppDeploymentSpec.builder()
                .supportedDeploymentEnvironments(Collections.singletonList(AppDeploymentEnv.KUBERNETES))
                .kubernetesTemplate(new KubernetesTemplate("chartName", "chartVersion", null))
                .accessMethods(Set.of(
                        AppAccessMethod.builder()
                                .type(ServiceAccessMethodType.EXTERNAL).name("name").tag("tag").conditionType(ConditionType.DEPLOYMENT_PARAMETER).condition("valid")
                                .build()))
                .storageVolumes(Set.of(new AppStorageVolume(ServiceStorageVolumeType.MAIN, 2, null)))
                .globalDeployParameters(getStringStringMap())
                .deployParameters(getParameterTypeStringMap())
                .build();
        ArgumentCaptor<KubernetesNmServiceInfo> serviceInfo = ArgumentCaptor.forClass(KubernetesNmServiceInfo.class);

        manager.verifyDeploymentEnvironmentSupportAndBuildNmServiceInfo(DEPLOYMENT_ID, deployment, spec);

        verify(repositoryManager, times(1)).storeService(serviceInfo.capture());
        assertEquals(DEPLOYMENT_ID, serviceInfo.getValue().getDeploymentId());
        Optional<ServiceAccessMethod> accessMethod = serviceInfo.getValue().getAccessMethods().stream().findFirst();
        assertTrue(accessMethod.isPresent());
        assertEquals("valid", accessMethod.get().getCondition());
        assertTrue(accessMethod.get().isEnabled());
        assertResolvedAdditionalParameters(serviceInfo.getValue().getAdditionalParameters());
    }

    /**
     * Verifies the additional parameters produced for the deployment spec built
     * with {@link #getStringStringMap()} and {@link #getParameterTypeStringMap()}:
     * literal values are passed through, placeholders are resolved to random
     * strings/numbers, and deploy parameters are mapped to their parameter types.
     */
    private void assertResolvedAdditionalParameters(Map<String, String> additionalParameters) {
        assertNotNull(additionalParameters);
        assertEquals(21, additionalParameters.size());
        assertEquals("customvalue1", additionalParameters.get("customkey1"));
        assertEquals("customvalue2", additionalParameters.get("customkey2"));
        assertEquals(additionalParameters.get("customkey3"), additionalParameters.get("customkey5"));
        assertEquals(4, additionalParameters.get("customkey3").length());
        assertEquals(49, additionalParameters.get("customkey4").length());
        assertTrue(additionalParameters.get("customkey4").matches("beginning-(.*)-ending"));
        assertEquals("hostname", additionalParameters.get("smtpHostname"));
        assertEquals("5", additionalParameters.get("smtpPort"));
        assertEquals("host:port", additionalParameters.get("smtpHostnameWithPort"));
        assertEquals("username", additionalParameters.get("smtpUsername"));
        assertEquals("password", additionalParameters.get("smtpPassword"));
        assertEquals("@fromdomain", additionalParameters.get("smtpFromDefaultDomain"));
        assertEquals("domain", additionalParameters.get("domainCodeName"));
        assertEquals("extBaseUrl", additionalParameters.get("baseUrl"));
        assertEquals("descriptiveDeploymentId", additionalParameters.get("releaseName"));
        assertEquals("appInstanceName", additionalParameters.get("appInstanceName"));
        assertNotNull(additionalParameters.get("RANDOM_STRING_4"));
        assertNotNull(additionalParameters.get("RANDOM_STRING_32"));
        assertEquals(10, additionalParameters.get("customkey6").length());
        assertEquals(8, additionalParameters.get("customkey7").length());
        assertTrue(additionalParameters.get("customkey6").matches("[0-9a-f]+"));
        assertTrue(additionalParameters.get("customkey7").matches("\\d+"));
    }

    @Test
    void shouldResolveGlobalDeployParameterVariableReferenceWithDeploymentDomain() {
        AppDeployment deployment = AppDeployment.builder()
                .deploymentId(DEPLOYMENT_ID)
                .descriptiveDeploymentId(Identifier.newInstance("descriptiveDeploymentId"))
                .domain("testdom")
                .deploymentName("appInstanceName")
                .build();
        AppDeploymentSpec spec = AppDeploymentSpec.builder()
                .supportedDeploymentEnvironments(Collections.singletonList(AppDeploymentEnv.KUBERNETES))
                .kubernetesTemplate(new KubernetesTemplate("chartName", "chartVersion", null))
                .accessMethods(Set.of(
                        AppAccessMethod.builder()
                                .type(ServiceAccessMethodType.EXTERNAL).name("name").tag("tag")
                                .build()))
                .storageVolumes(Set.of(new AppStorageVolume(ServiceStorageVolumeType.MAIN, 2, null)))
                .globalDeployParameters(Map.of("smtp.host", "${var:smtp.host}"))
                .build();
        when(variableService.getRawValue("smtp.host", "testdom")).thenReturn("smtp.example.com");

        ArgumentCaptor<KubernetesNmServiceInfo> serviceInfo = ArgumentCaptor.forClass(KubernetesNmServiceInfo.class);
        manager.verifyDeploymentEnvironmentSupportAndBuildNmServiceInfo(DEPLOYMENT_ID, deployment, spec);

        // the effective value is resolved using the domain of the deployment, so that
        // a domain level variable takes precedence over an instance level one
        verify(variableService).getRawValue("smtp.host", "testdom");
        verify(repositoryManager, times(1)).storeService(serviceInfo.capture());
        assertEquals("smtp.example.com", serviceInfo.getValue().getAdditionalParameters().get("smtp.host"));
    }

    private Map<String, String> getStringStringMap() {
        Map<String, String> globalDeployParameters = new HashMap<>();
        globalDeployParameters.put("customkey1", "customvalue1");
        globalDeployParameters.put("customkey2", "customvalue2");
        globalDeployParameters.put("customkey3", "%RANDOM_STRING_4%");
        globalDeployParameters.put("customkey4", "beginning-%RANDOM_STRING_32%-ending");
        globalDeployParameters.put("customkey5", "%RANDOM_STRING_4%");
        globalDeployParameters.put("customkey6", "%RANDOM_HEX_10%");
        globalDeployParameters.put("customkey7", "%RANDOM_NUMBER_8%");
        return globalDeployParameters;
    }

    private Map<String, String> getParameterTypeStringMap() {
        Map<String, String> deployParameters = new HashMap<>();
        deployParameters.put(ParameterType.SMTP_HOSTNAME.toString(), "smtpHostname");
        deployParameters.put(ParameterType.SMTP_PORT.toString(), "smtpPort");
        deployParameters.put(ParameterType.SMTP_USERNAME.toString(), "smtpUsername");
        deployParameters.put(ParameterType.SMTP_PASSWORD.toString(), "smtpPassword");
        deployParameters.put(ParameterType.SMTP_HOST_WITH_PORT.name(), "smtpHostnameWithPort");
        deployParameters.put(ParameterType.SMTP_FROM_DEFAULT_DOMAIN.name(), "smtpFromDefaultDomain");
        deployParameters.put(ParameterType.DOMAIN_CODENAME.toString(), "domainCodeName");
        deployParameters.put(ParameterType.BASE_URL.toString(), "baseUrl");
        deployParameters.put(ParameterType.RELEASE_NAME.toString(), "releaseName");
        deployParameters.put(ParameterType.APP_INSTANCE_NAME.toString(), "appInstanceName");
        return deployParameters;
    }

    @Test
    void shouldVerifyRequest() {
        assertDoesNotThrow(() -> {
            manager.verifyRequestAndObtainInitialDeploymentDetails(DEPLOYMENT_ID);
        });
    }

    @Test
    void shouldVerifyRequestAndThrowException() {
        doThrow(new KClusterCheckException("")).when(clusterValidator).checkClusterStatusAndPrerequisites();
        assertThrows(ContainerOrchestratorInternalErrorException.class, () -> manager.verifyRequestAndObtainInitialDeploymentDetails(DEPLOYMENT_ID));
    }

    @Test
    void shouldPrepareDeploymentEnvironmentWithNoRepo() {
        when(ingressManager.getControllerConfigOption()).thenReturn(IngressControllerConfigOption.USE_EXISTING);
        manager.prepareDeploymentEnvironment(DEPLOYMENT_ID, false);
        verifyNoMoreInteractions(gitLabManager);
    }

    @Test
    void shouldPrepareDeploymentEnvironmentWithRepo() {
        when(ingressManager.getControllerConfigOption()).thenReturn(IngressControllerConfigOption.USE_EXISTING);
        manager.prepareDeploymentEnvironment(DEPLOYMENT_ID, true);
        verify(gitLabManager, times(1)).validateGitLabInstance();
    }

    @Test
    void shouldTriggerServiceDeployment() {
        when(ingressResourceManager.generateServiceExternalURL("domain", "DeploymentName", null, false)).thenReturn("base.url");
        when(ingressManager.getPublicServiceDomain()).thenReturn("public-base.url");
        manager.deployNmService(DEPLOYMENT_ID);
        ArgumentCaptor<Set<ServiceAccessMethod>> accessMethodsArg = ArgumentCaptor.forClass(HashSet.class);
        verify(repositoryManager, times(1)).updateKServiceAccessMethods(accessMethodsArg.capture());
        assertEquals(10, accessMethodsArg.getValue().size());
        assertTrue(accessMethodsArg.getValue().stream().anyMatch(m ->
                m.isOfType(ServiceAccessMethodType.DEFAULT)
                        && m.getName().equals("Default")
                        && m.getProtocol().equals("Web")
                        && m.getUrl().equals("base.url")));
        assertTrue(accessMethodsArg.getValue().stream().anyMatch(m ->
                m.isOfType(ServiceAccessMethodType.EXTERNAL)
                        && m.getName().equals("web-service")
                        && m.getProtocol().equals("Web")
                        && m.getUrl().equals("web-service-base.url")
                        && m.isEnabled()));
        assertTrue(accessMethodsArg.getValue().stream().anyMatch(m ->
                m.isOfType(ServiceAccessMethodType.EXTERNAL)
                        && m.getName().equals("web-service-conditional-1")
                        && m.getProtocol().equals("Web")
                        && m.getUrl().equals("web-service-conditional-1-base.url")
                        && m.isEnabled()));
        assertTrue(accessMethodsArg.getValue().stream().anyMatch(m ->
                m.isOfType(ServiceAccessMethodType.EXTERNAL)
                        && m.getName().equals("web-service-conditional-2")
                        && m.getProtocol().equals("Web")
                        && m.getUrl().equals("web-service-conditional-2-base.url")
                        && !m.isEnabled()));
        assertTrue(accessMethodsArg.getValue().stream().anyMatch(m ->
                m.isOfType(ServiceAccessMethodType.PUBLIC)
                        && m.getName().equals("public-service")
                        && m.getProtocol().equals("Public")
                        && m.getUrl().equals("deploymentname-domain.public-base.url")));
        verify(serviceLifecycleManager, times(1)).deployService(DEPLOYMENT_ID);
    }

    @Test
    void shouldTriggerServiceRestart() {
        manager.restartNmService(DEPLOYMENT_ID);
        verify(serviceOperationsManager, times(1)).restartService(DEPLOYMENT_ID);
    }

    @Test
    void shouldVerifyThatServiceIsDeployedAndUpdateServiceIp() {
        when(serviceLifecycleManager.checkServiceDeployed(any(Identifier.class))).thenReturn(true);
        when(kubernetesApiJanitorService.checkIfReady(any(), any(), any())).thenReturn(true);
        when(kubernetesApiJanitorService.retrieveServiceIp(null, Identifier.newInstance("deploymentId"), "domain"))
                .thenReturn("192.168.100.1");
        when(kubernetesApiJanitorService.retrieveServiceIp(null, Identifier.newInstance("deploymentId-component1"), "domain"))
                .thenReturn("192.168.100.2");
        when(kubernetesApiJanitorService.checkServiceExists(any(), any(), any())).thenReturn(false);
        assertDoesNotThrow(() -> manager.checkService(Identifier.newInstance("deploymentId")));

        ArgumentCaptor<Set<ServiceAccessMethod>> accessMethodsArg = ArgumentCaptor.forClass(HashSet.class);
        verify(repositoryManager, times(2)).updateKServiceAccessMethods(accessMethodsArg.capture());
        assertEquals(10, accessMethodsArg.getAllValues().getFirst().size());
        assertTrue(accessMethodsArg.getAllValues().getFirst().stream().anyMatch(m ->
                m.isOfType(ServiceAccessMethodType.INTERNAL)
                        && m.getName().equals("ssh-service")
                        && m.getProtocol().equals("SSH")
                        && m.getUrl().equals("netops@192.168.100.1")));
        assertTrue(accessMethodsArg.getAllValues().getFirst().stream().anyMatch(m ->
                m.isOfType(ServiceAccessMethodType.INTERNAL)
                        && m.getName().equals("ssh-service-with-port")
                        && m.getProtocol().equals("SSH")
                        && m.getUrl().equals("netops@192.168.100.1 (port: 22)")));
        assertTrue(accessMethodsArg.getAllValues().getFirst().stream().anyMatch(m ->
                m.isOfType(ServiceAccessMethodType.INTERNAL)
                        && m.getName().equals("ssh-service-with-access-user")
                        && m.getProtocol().equals("SSH")
                        && m.getUrl().equals("testUser@192.168.100.1")));
        assertTrue(accessMethodsArg.getAllValues().getFirst().stream().anyMatch(m ->
                m.isOfType(ServiceAccessMethodType.INTERNAL)
                        && m.getName().equals("data-service-with-access-user")
                        && m.getProtocol().equals("DATA")
                        && m.getUrl().equals("testUser@192.168.100.1")));
        assertTrue(accessMethodsArg.getAllValues().getFirst().stream().anyMatch(m ->
                m.isOfType(ServiceAccessMethodType.INTERNAL)
                        && m.getName().equals("data-service")
                        && m.getProtocol().equals("DATA")
                        && m.getUrl().equals("192.168.100.2")));
    }

    @Test
    void shouldVerifyThatServiceIsDeployedWithoutServiceIp() {
        when(serviceLifecycleManager.checkServiceDeployed(any(Identifier.class))).thenReturn(true);
        when(kubernetesApiJanitorService.checkIfReady(any(), any(), any())).thenReturn(true);
        when(kubernetesApiJanitorService.retrieveServiceIp(any(), any(), any())).thenThrow(new JanitorException(""));
        when(kubernetesApiJanitorService.checkServiceExists(any(), any(), any())).thenReturn(false);
        assertDoesNotThrow(() -> manager.checkService(Identifier.newInstance("deploymentId")));
        verify(repositoryManager, times(1)).updateKServiceAccessMethods(any());
    }

    @Test
    void shouldReturnFalseSinceServiceNotDeployed() {
        when(serviceLifecycleManager.checkServiceDeployed(any(Identifier.class))).thenReturn(false);
        when(kubernetesApiJanitorService.checkIfReady(any(), any(), any())).thenReturn(false);
        assertFalse(manager.checkService(Identifier.newInstance("deploymentId")));
    }

    @Test
    void shouldRemoveService() {
        manager.removeNmService(DEPLOYMENT_ID);
        verify(serviceLifecycleManager, times(1)).deleteServiceIfExists(DEPLOYMENT_ID);
        verify(kubernetesApiJanitorService, times(1)).deleteConfigMapIfExists(null, Identifier.newInstance("deploymentId"), "domain");
        verify(kubernetesApiJanitorService, times(1)).deleteBasicAuthIfExists(null, Identifier.newInstance("deploymentId"), "domain");
        verify(kubernetesApiJanitorService, times(1)).deleteTlsIfExists(null, Identifier.newInstance("deploymentId"), "domain");
        verifyNoMoreInteractions(ingressResourceManager);
    }

    @Test
    void shouldRetrieveServiceAccessDetails() {
        KubernetesNmServiceInfo service = new KubernetesNmServiceInfo();
        Set<ServiceAccessMethod> accessMethods = new HashSet<>();
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.EXTERNAL, "web-service", "app1.nmaas.eu", "Web", null));
        accessMethods.add(ServiceAccessMethod.builder()
                .type(ServiceAccessMethodType.EXTERNAL)
                .name("web-service-disabled")
                .url("app2.nmaas.eu")
                .protocol("Web")
                .enabled(false)
                .build());
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.INTERNAL, "ssh-service", "192.168.1.1", "SSH", null));
        service.setAccessMethods(accessMethods);
        when(repositoryManager.loadService(DEPLOYMENT_ID)).thenReturn(service);

        AppUiAccessDetails appUiAccessDetails = manager.serviceAccessDetails(DEPLOYMENT_ID);

        assertEquals(2, appUiAccessDetails.getServiceAccessMethods().size());
        assertTrue(appUiAccessDetails.getServiceAccessMethods().stream().anyMatch(m ->
                m.getType().equals(ServiceAccessMethodTypeDto.EXTERNAL)
                        && m.getName().equals("web-service")
                        && m.getProtocol().equals("Web")
                        && m.getUrl().equals("app1.nmaas.eu")
        ));
        assertTrue(appUiAccessDetails.getServiceAccessMethods().stream().anyMatch(m ->
                m.getType().equals(ServiceAccessMethodTypeDto.INTERNAL)
                        && m.getName().equals("ssh-service")
                        && m.getProtocol().equals("SSH")
                        && m.getUrl().equals("192.168.1.1")
        ));
    }

    @Test
    void shouldRetrieveServiceAccessDetailsWithExternalServiceSuffix() {
        KubernetesNmServiceInfo service = new KubernetesNmServiceInfo();
        Set<ServiceAccessMethod> accessMethods = new HashSet<>();
        Map<HelmChartIngressVariable, String> webAccessDeploymentParameters = new EnumMap<>(HelmChartIngressVariable.class);
        webAccessDeploymentParameters.put(HelmChartIngressVariable.EXTERNAL_SERVICE_SUFFIX, "custom-path");
        Map<HelmChartIngressVariable, String> disabledAccessDeploymentParameters = new EnumMap<>(HelmChartIngressVariable.class);
        disabledAccessDeploymentParameters.put(HelmChartIngressVariable.EXTERNAL_SERVICE_SUFFIX, "disabled-path");
        accessMethods.add(new ServiceAccessMethod(ServiceAccessMethodType.EXTERNAL, "web-service", "app1.nmaas.eu", "Web", webAccessDeploymentParameters));
        accessMethods.add(ServiceAccessMethod.builder()
                .type(ServiceAccessMethodType.EXTERNAL)
                .name("web-service-disabled")
                .url("app2.nmaas.eu")
                .protocol("Web")
                .enabled(false)
                .deployParameters(disabledAccessDeploymentParameters)
                .build());
        service.setAccessMethods(accessMethods);
        when(repositoryManager.loadService(DEPLOYMENT_ID)).thenReturn(service);

        AppUiAccessDetails appUiAccessDetails = manager.serviceAccessDetails(DEPLOYMENT_ID);

        assertEquals(1, appUiAccessDetails.getServiceAccessMethods().size());
        assertTrue(appUiAccessDetails.getServiceAccessMethods().stream().anyMatch(m ->
                m.getType().equals(ServiceAccessMethodTypeDto.EXTERNAL)
                        && m.getName().equals("web-service")
                        && m.getProtocol().equals("Web")
                        && m.getUrl().equals("app1.nmaas.eu/custom-path")
        ));
    }

}
