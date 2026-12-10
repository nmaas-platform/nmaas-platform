package net.geant.nmaas.portal.api.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.transaction.Transactional;
import jakarta.transaction.Transactional.TxType;
import net.geant.nmaas.api.dto.domains.DomainRequest;
import net.geant.nmaas.api.dto.users.ExternalUserMapperInputDto;
import net.geant.nmaas.api.dto.users.ExternalUserMapperTypeDto;
import net.geant.nmaas.api.dto.users.RoleDto;
import net.geant.nmaas.portal.api.BaseControllerTestSetup;
import net.geant.nmaas.portal.persistence.entity.Role;
import net.geant.nmaas.portal.persistence.repositories.ExternalUserMapperRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Integration tests of the external user mappers management API: CRUD
 * restricted to system administrators (phase 1), with the validation rules
 * of the service applied through the real HTTP layer.
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest
@Transactional(value = TxType.REQUIRES_NEW)
class ExternalUserMappersControllerIntTest extends BaseControllerTestSetup {

    private static final String LIST_ALL_URL = "/api/v1/external-mappers";

    private static final String DOMAIN_NAME = "mapperdomain";

    @Autowired
    private ExternalUserMapperRepository mapperRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String adminToken;

    private String userToken;

    private Long domainId;

    @BeforeEach
    void setUp() {
        mvc = createMVC();
        domains.createGlobalDomain();
        domainId = domains.createDomain(new DomainRequest(DOMAIN_NAME, DOMAIN_NAME, true)).getId();
        adminToken = getValidUserTokenFor(Role.ROLE_SYSTEM_ADMIN);
        userToken = getValidUserTokenFor(Role.ROLE_USER);
    }

    @Test
    void shouldCreateListUpdateAndDeleteMapperAsSystemAdmin() throws Exception {
        String createUrl = "/api/v1/domains/" + domainId + "/external-mappers";
        ExternalUserMapperInputDto input = new ExternalUserMapperInputDto(
                RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", 0, true);

        String body = mvc.perform(post(createUrl)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(input)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.domainId").value(domainId))
                .andExpect(jsonPath("$.domainName").value(DOMAIN_NAME))
                .andExpect(jsonPath("$.role").value("ROLE_USER"))
                .andExpect(jsonPath("$.matcherType").value("EMAIL_DOMAIN"))
                .andExpect(jsonPath("$.value").value("example.com"))
                .andExpect(jsonPath("$.priority").value(0))
                .andExpect(jsonPath("$.enabled").value(true))
                .andReturn().getResponse().getContentAsString();
        long mapperId = objectMapper.readTree(body).get("id").asLong();
        assertTrue(mapperRepository.findById(mapperId).isPresent(), "the mapper must be persisted");

        mvc.perform(get(LIST_ALL_URL).header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + mapperId + ")].domainName").value(DOMAIN_NAME));

        mvc.perform(get("/api/v1/domains/" + domainId + "/external-mappers")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + mapperId + ")]").isNotEmpty());

        ExternalUserMapperInputDto updated = new ExternalUserMapperInputDto(
                RoleDto.ROLE_GUEST, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "updated.example.com", 5, false);
        mvc.perform(put(LIST_ALL_URL + "/" + mapperId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updated)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ROLE_GUEST"))
                .andExpect(jsonPath("$.value").value("updated.example.com"))
                .andExpect(jsonPath("$.priority").value(5))
                .andExpect(jsonPath("$.enabled").value(false));

        mvc.perform(delete(LIST_ALL_URL + "/" + mapperId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        assertFalse(mapperRepository.findById(mapperId).isPresent(), "the mapper must be removed");
    }

    @Test
    void shouldRejectAccessForNonSystemAdmin() throws Exception {
        String createUrl = "/api/v1/domains/" + domainId + "/external-mappers";
        ExternalUserMapperInputDto input = new ExternalUserMapperInputDto(
                RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", 0, true);

        mvc.perform(get(LIST_ALL_URL).header("Authorization", "Bearer " + userToken))
                .andExpect(status().isUnauthorized());

        mvc.perform(post(createUrl)
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(input)))
                .andExpect(status().isUnauthorized());

        mvc.perform(get(createUrl))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRejectMapperTargetingGlobalDomain() throws Exception {
        Long globalDomainId = domains.getGlobalDomain().orElseThrow().getId();
        ExternalUserMapperInputDto input = new ExternalUserMapperInputDto(
                RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", 0, true);

        mvc.perform(post("/api/v1/domains/" + globalDomainId + "/external-mappers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(input)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void shouldRejectUnknownDomain() throws Exception {
        ExternalUserMapperInputDto input = new ExternalUserMapperInputDto(
                RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", 0, true);

        mvc.perform(post("/api/v1/domains/404123/external-mappers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(input)))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectDisallowedRole() throws Exception {
        ExternalUserMapperInputDto input = new ExternalUserMapperInputDto(
                RoleDto.ROLE_SYSTEM_ADMIN, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", 0, true);

        mvc.perform(post("/api/v1/domains/" + domainId + "/external-mappers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(input)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void shouldRejectEmailDomainMatcherWithClaim() throws Exception {
        ExternalUserMapperInputDto input = new ExternalUserMapperInputDto(
                RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, "groups", "example.com", 0, true);

        mvc.perform(post("/api/v1/domains/" + domainId + "/external-mappers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(input)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void shouldRejectInvalidRegularExpression() throws Exception {
        ExternalUserMapperInputDto input = new ExternalUserMapperInputDto(
                RoleDto.ROLE_USER, ExternalUserMapperTypeDto.CLAIM_REGEX, "employee_id", "[invalid", 0, true);

        mvc.perform(post("/api/v1/domains/" + domainId + "/external-mappers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(input)))
                .andExpect(status().isNotAcceptable());
    }

    @Test
    void shouldReturnNotFoundForUnknownMapper() throws Exception {
        ExternalUserMapperInputDto input = new ExternalUserMapperInputDto(
                RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", 0, true);

        mvc.perform(put(LIST_ALL_URL + "/404123")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(input)))
                .andExpect(status().isNotFound());

        mvc.perform(delete(LIST_ALL_URL + "/404123")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldCreateClaimBasedMapper() throws Exception {
        ExternalUserMapperInputDto input = new ExternalUserMapperInputDto(
                RoleDto.ROLE_DOMAIN_ADMIN, ExternalUserMapperTypeDto.CLAIM_CONTAINS, "realm_access.roles", "nmaas-admins", 10, true);

        String body = mvc.perform(post("/api/v1/domains/" + domainId + "/external-mappers")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(input)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.claim").value("realm_access.roles"))
                .andExpect(jsonPath("$.matcherType").value("CLAIM_CONTAINS"))
                .andReturn().getResponse().getContentAsString();

        assertNotNull(objectMapper.readTree(body).get("id").asLong());
    }

}
