package net.geant.nmaas.kubernetes;

import net.geant.nmaas.api.dto.kubernetes.KClusterDto.KClusterDeploymentDto;
import net.geant.nmaas.kubernetes.remote.entities.KCluster;
import net.geant.nmaas.kubernetes.remote.entities.KClusterDeployment;
import net.geant.nmaas.kubernetes.remote.entities.NamespaceConfigOption;
import net.geant.nmaas.orchestration.entities.DomainTechDetails;
import net.geant.nmaas.orchestration.repositories.DomainTechDetailsRepository;
import net.geant.nmaas.portal.persistence.entity.Domain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KubernetesClusterDeploymentManagerTest {

    private static final String DOMAIN = "testDomain";

    private final DomainTechDetailsRepository domainTechDetailsRepository = mock(DomainTechDetailsRepository.class);

    private KubernetesClusterDeploymentManager manager;

    @BeforeEach
    void setup() {
        manager = new KubernetesClusterDeploymentManager(domainTechDetailsRepository);
    }

    @Test
    void shouldReturnEmptyStorageClassName() {
        manager.setNamespaceConfigOption(NamespaceConfigOption.USE_DEFAULT_NAMESPACE);
        manager.setDefaultNamespace("testNamespace");
        manager.setDefaultStorageClass(null);
        when(domainTechDetailsRepository.findByDomainCodename(DOMAIN)).thenReturn(Optional.empty());
        assertThat(manager.getStorageClass(DOMAIN).isPresent(), is(false));
    }

    @Test
    void shouldReturnProperStorageClassName() {
        manager.setDefaultStorageClass("testClusterStorageClass");
        when(domainTechDetailsRepository.findByDomainCodename(DOMAIN)).thenReturn(Optional.empty());
        assertThat(manager.getStorageClass(DOMAIN).get(), is(manager.getKClusterDeploymentDto().getDefaultStorageClass()));

        DomainTechDetails domainTechDetails = new DomainTechDetails(1L, DOMAIN, null, "domainNamespace", null, null);
        Domain domain = new Domain("Domain Name", DOMAIN, false);
        domain.setDomainTechDetails(domainTechDetails);
        when(domainTechDetailsRepository.findByDomainCodename(DOMAIN)).thenReturn(Optional.of(domain.getDomainTechDetails()));
        assertThat(manager.getStorageClass(DOMAIN).get(), is(manager.getKClusterDeploymentDto().getDefaultStorageClass()));

        domainTechDetails = new DomainTechDetails(1L, DOMAIN, null, "domainNamespace", "", null);
        domain.setDomainTechDetails(domainTechDetails);
        when(domainTechDetailsRepository.findByDomainCodename(DOMAIN)).thenReturn(Optional.of(domain.getDomainTechDetails()));
        assertThat(manager.getStorageClass(DOMAIN).get(), is(manager.getKClusterDeploymentDto().getDefaultStorageClass()));

        domainTechDetails = new DomainTechDetails(1L, DOMAIN, null, "domainNamespace", "domainStorageClass", null);
        domain.setDomainTechDetails(domainTechDetails);
        when(domainTechDetailsRepository.findByDomainCodename(DOMAIN)).thenReturn(Optional.of(domain.getDomainTechDetails()));
        assertThat(manager.getStorageClass(DOMAIN).get(), is(domain.getDomainTechDetails().getKubernetesStorageClass()));
    }

    @Test
    void shouldThrowExceptionDuringNamespaceConfigOptionValidation() {
        manager.setNamespaceConfigOption(NamespaceConfigOption.USE_DEFAULT_NAMESPACE);
        manager.setDefaultNamespace(null);
        KClusterDeploymentDto dto = manager.getKClusterDeploymentDto();
        assertThrows(IllegalArgumentException.class, () -> manager.getNamespaceConfigOption().validate(dto));
    }

    @Test
    void shouldReturnProperNamespace() {
        when(domainTechDetailsRepository.findByDomainCodename(DOMAIN)).thenReturn(Optional.empty());
        manager.setNamespaceConfigOption(NamespaceConfigOption.USE_DEFAULT_NAMESPACE);
        manager.setDefaultNamespace("testNamespace");
        assertThat(manager.namespace(DOMAIN), is("testNamespace"));
    }

    @Test
    void shouldReturnProperNamespaceFromDomain() {
        DomainTechDetails domainTechDetails = new DomainTechDetails(1L, DOMAIN, null, "domainNamespace", null, null);
        Domain domain = new Domain("Domain Name", DOMAIN, false);
        domain.setDomainTechDetails(domainTechDetails);
        when(domainTechDetailsRepository.findByDomainCodename(DOMAIN)).thenReturn(Optional.of(domain.getDomainTechDetails()));
        manager.setNamespaceConfigOption(NamespaceConfigOption.USE_DOMAIN_NAMESPACE);
        manager.setDefaultNamespace("testNamespace");
        assertThat(manager.namespace(DOMAIN), is("domainNamespace"));
    }

    @Test
    void shouldReturnRemoteClusterDefaultNamespace() {
        KCluster remoteCluster = remoteCluster(NamespaceConfigOption.USE_DEFAULT_NAMESPACE, "remoteNamespace");

        assertThat(manager.namespace(remoteCluster, DOMAIN), is("remoteNamespace"));
    }

    @Test
    void shouldReturnRemoteClusterDomainNamespace() {
        DomainTechDetails domainTechDetails = new DomainTechDetails(1L, DOMAIN, null, "domainNamespace", null, null);
        when(domainTechDetailsRepository.findByDomainCodename(DOMAIN)).thenReturn(Optional.of(domainTechDetails));
        KCluster remoteCluster = remoteCluster(NamespaceConfigOption.USE_DOMAIN_NAMESPACE, "remoteNamespace");

        assertThat(manager.namespace(remoteCluster, DOMAIN), is("domainNamespace"));
    }

    @Test
    void shouldReturnGeneratedNamespaceForRemoteClusterWithoutDomainNamespace() {
        when(domainTechDetailsRepository.findByDomainCodename(DOMAIN)).thenReturn(Optional.empty());
        KCluster remoteCluster = remoteCluster(NamespaceConfigOption.USE_DOMAIN_NAMESPACE, "remoteNamespace");

        assertThat(manager.namespace(remoteCluster, DOMAIN), is("nmaas-ns-testDomain"));
    }

    @Test
    void shouldReturnGeneratedNamespaceForRemoteClusterCreateNamespaceOption() {
        KCluster remoteCluster = remoteCluster(NamespaceConfigOption.CREATE_NAMESPACE, "remoteNamespace");

        assertThat(manager.namespace(remoteCluster, DOMAIN), is("nmaas-ns-testDomain"));
    }

    private KCluster remoteCluster(NamespaceConfigOption namespaceConfigOption, String defaultNamespace) {
        return KCluster.builder()
                .deployment(KClusterDeployment.builder()
                        .namespaceConfigOption(namespaceConfigOption)
                        .defaultNamespace(defaultNamespace)
                        .build())
                .build();
    }

}
