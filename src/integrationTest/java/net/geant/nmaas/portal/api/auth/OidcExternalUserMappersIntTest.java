package net.geant.nmaas.portal.api.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.transaction.Transactional;
import jakarta.transaction.Transactional.TxType;
import net.geant.nmaas.api.dto.domains.DomainRequest;
import net.geant.nmaas.api.dto.portal.api.ConfigurationDto;
import net.geant.nmaas.portal.api.i18n.api.I18nDto;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.ExternalUserMapper;
import net.geant.nmaas.portal.persistence.entity.ExternalUserMapperType;
import net.geant.nmaas.portal.persistence.entity.Role;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.persistence.repositories.ExternalUserMapperRepository;
import net.geant.nmaas.portal.persistence.repositories.InternationalizationSimpleRepository;
import net.geant.nmaas.portal.persistence.repositories.UserRoleRepository;
import net.geant.nmaas.portal.service.ConfigurationManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests of the external user mapper evaluation during the OIDC
 * first-login registration ({@code POST /oidc/approvals}): matching rules
 * grant roles in their target domains, the lowest priority rule wins within
 * a single domain, existing accounts accepting approvals are never touched,
 * and the platform-wide default domain remains the fallback when no rule
 * matches.
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest
@Transactional(value = TxType.REQUIRES_NEW)
class OidcExternalUserMappersIntTest extends AbstractOidcFlowIntTest {

    private static final String APPROVALS_URL = "/api/v1/oidc/approvals";

    @Autowired
    private ExternalUserMapperRepository mapperRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private ConfigurationManager configurationManager;

    @Autowired
    private InternationalizationSimpleRepository internationalizationRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private Domain customerDomain;

    private Domain researchDomain;

    @BeforeEach
    void setUp() {
        createMVC();
        STUB_IDP.reset();
        if (internationalizationRepository.findAll().stream().noneMatch(lang -> lang.getLanguage().equalsIgnoreCase("en"))) {
            internationalizationRepository.save(new I18nDto("en", true, "{\"content\":\"content\"}").getAsInternationalizationSimple());
        }
        customerDomain = domains.createDomain(new DomainRequest("MapperCustomers", "mappercust", true));
        researchDomain = domains.createDomain(new DomainRequest("MapperResearch", "mapperres", true));
    }

    @AfterEach
    void restoreConfiguration() {
        ConfigurationDto configuration = configurationManager.getConfiguration();
        configuration.setMaintenance(false);
        configuration.setDefaultDomainForExternalUsers(null);
        configurationManager.updateConfiguration(configuration.getId(), configuration);
    }

    @Test
    void shouldAssignRolesFromMatchingMappersToNewUser() throws Exception {
        mapperRepository.save(new ExternalUserMapper(
                null, customerDomain, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "example.com", 0, true));
        mapperRepository.save(new ExternalUserMapper(
                null, researchDomain, Role.ROLE_GUEST, ExternalUserMapperType.CLAIM_CONTAINS, "groups", "nmaas-testers", 10, true));

        String email = "mapper-new@example.com";
        String idToken = STUB_IDP.mintValidIdToken("mapper-new-sub", email, null,
                Map.of("groups", List.of("other-group", "nmaas-testers")));

        mvc.perform(post(APPROVALS_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new OidcApprovals(idToken, "mapper-new", true, true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        User registered = userRepository.findByEmail(email).orElseThrow();
        assertTrue(rolesInDomain(registered, customerDomain).contains(Role.ROLE_USER),
                "the email domain mapper must grant ROLE_USER in the customer domain");
        assertTrue(rolesInDomain(registered, researchDomain).contains(Role.ROLE_GUEST),
                "the groups claim mapper must grant ROLE_GUEST in the research domain");
        assertEquals(customerDomain.getId(), registered.getDefaultDomain(),
                "the default domain must follow the highest priority match");
    }

    @Test
    void shouldResolveConflictingRulesWithinOneDomainByPriority() throws Exception {
        mapperRepository.save(new ExternalUserMapper(
                null, customerDomain, Role.ROLE_GUEST, ExternalUserMapperType.EMAIL_DOMAIN, null, "example.com", 10, true));
        mapperRepository.save(new ExternalUserMapper(
                null, customerDomain, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "example.com", 0, true));

        String email = "mapper-priority@example.com";
        String idToken = STUB_IDP.mintValidIdToken("mapper-priority-sub", email);

        mvc.perform(post(APPROVALS_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new OidcApprovals(idToken, "mapper-priority", true, true))))
                .andExpect(status().isOk());

        User registered = userRepository.findByEmail(email).orElseThrow();
        assertEquals(Set.of(Role.ROLE_USER), rolesInDomain(registered, customerDomain),
                "the lowest priority value must win within a single domain");
    }

    @Test
    void shouldNotApplyMappersWhenExistingUserAcceptsApprovals() throws Exception {
        seedUser("mapper-existing", "mapper-existing@example.com", "MapperS3cret!", "mapper-existing-sub", false, false);
        mapperRepository.save(new ExternalUserMapper(
                null, customerDomain, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "example.com", 0, true));

        String idToken = STUB_IDP.mintValidIdToken("mapper-existing-sub", "mapper-existing@example.com");

        // the approvals endpoint also serves existing accounts accepting pending
        // AUP and Privacy Notice approvals, but external user mappers are evaluated
        // for accounts created at their first login only, so they can never touch
        // the manually managed roles of existing accounts
        mvc.perform(post(APPROVALS_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new OidcApprovals(idToken, "mapper-existing", true, true))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        User existing = userRepository.findByEmail("mapper-existing@example.com").orElseThrow();
        assertTrue(existing.isTermsOfUseAccepted(), "the existing account must keep the accepted terms of use");
        assertTrue(existing.isPrivacyPolicyAccepted(), "the existing account must keep the accepted privacy notice");
        assertTrue(rolesInDomain(existing, customerDomain).isEmpty(),
                "manually managed roles of existing accounts must never be touched by mappers");
    }

    @Test
    void shouldFallBackToDefaultDomainWhenNoMapperMatches() throws Exception {
        mapperRepository.save(new ExternalUserMapper(
                null, researchDomain, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "unmatched.edu", 0, true));
        ConfigurationDto configuration = configurationManager.getConfiguration();
        configuration.setDefaultDomainForExternalUsers(customerDomain.getId());
        configurationManager.updateConfiguration(configuration.getId(), configuration);

        String email = "mapper-fallback@example.com";
        String idToken = STUB_IDP.mintValidIdToken("mapper-fallback-sub", email);

        mvc.perform(post(APPROVALS_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new OidcApprovals(idToken, "mapper-fallback", true, true))))
                .andExpect(status().isOk());

        User registered = userRepository.findByEmail(email).orElseThrow();
        assertTrue(rolesInDomain(registered, customerDomain).contains(Role.ROLE_USER),
                "the platform-wide default domain must remain the fallback when no mapper matches");
        assertTrue(rolesInDomain(registered, researchDomain).isEmpty(),
                "a non-matching mapper must not grant anything");
    }

    /**
     * Roles granted to the user in the given domain, read with a fresh
     * database query: the roles collection of the managed user entity is not
     * updated when DomainService inserts membership rows directly.
     */
    private Set<Role> rolesInDomain(User user, Domain domain) {
        return userRoleRepository.findRolesByDomainAndUser(domain.getId(), user.getId());
    }

}
