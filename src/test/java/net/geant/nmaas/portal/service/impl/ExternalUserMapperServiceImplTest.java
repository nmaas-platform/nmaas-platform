package net.geant.nmaas.portal.service.impl;

import net.geant.nmaas.api.dto.users.ExternalUserMapperInputDto;
import net.geant.nmaas.api.dto.users.ExternalUserMapperTypeDto;
import net.geant.nmaas.api.dto.users.RoleDto;
import net.geant.nmaas.portal.api.exceptions.MissingElementException;
import net.geant.nmaas.portal.api.exceptions.ProcessingException;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.ExternalUserMapper;
import net.geant.nmaas.portal.persistence.entity.ExternalUserMapperType;
import net.geant.nmaas.portal.persistence.entity.Role;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.persistence.repositories.ExternalUserMapperRepository;
import net.geant.nmaas.portal.service.DomainService;
import net.geant.nmaas.portal.service.OidcUserClaims;
import net.geant.nmaas.portal.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExternalUserMapperServiceImplTest {

    private static final Domain GLOBAL = new Domain(1L, "GLOBAL", "GLOBAL");
    private static final Domain DOMAIN1 = new Domain(2L, "domain1", "D1");
    private static final Domain DOMAIN2 = new Domain(3L, "domain2", "D2");

    @Mock
    private ExternalUserMapperRepository repository;

    @Mock
    private DomainService domains;

    @Mock
    private UserService userService;

    @InjectMocks
    private ExternalUserMapperServiceImpl service;

    private User user;

    @BeforeEach
    void setUp() {
        user = new User("newuser", true, "password", GLOBAL, Role.ROLE_GUEST);
        user.setId(99L);
    }

    @Test
    void shouldMatchEmailDomainCaseInsensitively() {
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "Example.com", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));

        boolean applied = service.applyMatchingMappers(user,
                new OidcUserClaims("sub-1", "NewUser@example.COM", null, null, null));

        assertTrue(applied);
        verify(domains).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_USER);
    }

    @Test
    void shouldTolerateLeadingAtSignInEmailDomainValue() {
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "@example.com", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));

        boolean applied = service.applyMatchingMappers(user,
                new OidcUserClaims("sub-1", "user@example.com", null, null, null));

        assertTrue(applied);
        verify(domains).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_USER);
    }

    @Test
    void shouldNotMatchDifferentEmailDomain() {
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "other.com", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));

        boolean applied = service.applyMatchingMappers(user,
                new OidcUserClaims("sub-1", "user@example.com", null, null, null));

        assertFalse(applied);
        verifyNoInteractions(domains, userService);
    }

    @Test
    void shouldMatchClaimEquals() {
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_GUEST, ExternalUserMapperType.CLAIM_EQUALS, "affiliation", "staff", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));

        boolean applied = service.applyMatchingMappers(user, claims(Map.of("affiliation", "staff")));

        assertTrue(applied);
        verify(domains).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_GUEST);
    }

    @Test
    void shouldMatchClaimContainsAgainstCollectionElement() {
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.CLAIM_CONTAINS, "groups", "nmaas-users", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));

        boolean applied = service.applyMatchingMappers(user, claims(Map.of("groups", List.of("other-group", "nmaas-users"))));

        assertTrue(applied);
        verify(domains).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_USER);
    }

    @Test
    void shouldMatchClaimContainsSubstringInStringClaim() {
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.CLAIM_CONTAINS, "department", "physics", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));

        boolean applied = service.applyMatchingMappers(user, claims(Map.of("department", "physics-department")));

        assertTrue(applied);
        verify(domains).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_USER);
    }

    @Test
    void shouldMatchNestedClaimWithDotNotation() {
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_DOMAIN_ADMIN, ExternalUserMapperType.CLAIM_CONTAINS, "realm_access.roles", "admin", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));

        boolean applied = service.applyMatchingMappers(user,
                claims(Map.of("realm_access", Map.of("roles", List.of("offline_access", "admin")))));

        assertTrue(applied);
        verify(domains).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_DOMAIN_ADMIN);
    }

    @Test
    void shouldMatchClaimRegex() {
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.CLAIM_REGEX, "employee_id", "E[0-9]+", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));

        assertTrue(service.applyMatchingMappers(user, claims(Map.of("employee_id", "E123"))));
        verify(domains).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_USER);

        assertFalse(service.applyMatchingMappers(user, claims(Map.of("employee_id", "X123"))));
    }

    @Test
    void shouldNotMatchMissingClaim() {
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.CLAIM_EQUALS, "affiliation", "staff", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));

        assertFalse(service.applyMatchingMappers(user, claims(Map.of())));
        verifyNoInteractions(domains, userService);
    }

    @Test
    void shouldApplyOnlyLowestPriorityRulePerDomain() {
        ExternalUserMapper lowPriority = new ExternalUserMapper(
                2L, DOMAIN1, Role.ROLE_GUEST, ExternalUserMapperType.EMAIL_DOMAIN, null, "example.com", 10, true);
        ExternalUserMapper highPriority = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "example.com", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(highPriority, lowPriority));

        boolean applied = service.applyMatchingMappers(user,
                new OidcUserClaims("sub-1", "user@example.com", null, null, null));

        assertTrue(applied);
        verify(domains).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_USER);
        verify(domains, never()).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_GUEST);
    }

    @Test
    void shouldApplyMatchingRulesInAllDomainsAndSetDefaultDomainToHighestPriorityMatch() {
        ExternalUserMapper secondDomain = new ExternalUserMapper(
                3L, DOMAIN2, Role.ROLE_GUEST, ExternalUserMapperType.EMAIL_DOMAIN, null, "example.com", 5, true);
        ExternalUserMapper firstDomain = new ExternalUserMapper(
                4L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "example.com", 1, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(firstDomain, secondDomain));

        boolean applied = service.applyMatchingMappers(user,
                new OidcUserClaims("sub-1", "user@example.com", null, null, null));

        assertTrue(applied);
        verify(domains).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_USER);
        verify(domains).addMemberRole(DOMAIN2.getId(), user.getId(), Role.ROLE_GUEST);
        verify(userService).update(user);
        assertEquals(DOMAIN1.getId(), user.getDefaultDomain());
    }

    @Test
    void shouldNotChangeDefaultDomainWhenAlreadySet() {
        user.setDefaultDomain(DOMAIN2.getId());
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "example.com", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));

        assertTrue(service.applyMatchingMappers(user,
                new OidcUserClaims("sub-1", "user@example.com", null, null, null)));

        verify(userService, never()).update(any(User.class));
        assertEquals(DOMAIN2.getId(), user.getDefaultDomain());
    }

    @Test
    void shouldSkipMapperWhenTargetDomainIsNoLongerAvailable() {
        ExternalUserMapper mapper = new ExternalUserMapper(
                1L, DOMAIN1, Role.ROLE_USER, ExternalUserMapperType.EMAIL_DOMAIN, null, "example.com", 0, true);
        when(repository.findByEnabledTrueOrderByPriorityAscIdAsc()).thenReturn(List.of(mapper));
        doThrow(new net.geant.nmaas.portal.exceptions.ObjectNotFoundException("Domain not found"))
                .when(domains).addMemberRole(DOMAIN1.getId(), user.getId(), Role.ROLE_USER);

        assertFalse(service.applyMatchingMappers(user,
                        new OidcUserClaims("sub-1", "user@example.com", null, null, null)),
                "a mapper whose target domain is gone must be reported as not applied");
        verify(userService, never()).update(any(User.class));
    }

    @Test
    void shouldCreateMapperWithNormalizedValues() {
        when(domains.findDomain(DOMAIN1.getId())).thenReturn(Optional.of(DOMAIN1));
        when(domains.getGlobalDomain()).thenReturn(Optional.of(GLOBAL));
        when(repository.save(any(ExternalUserMapper.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(DOMAIN1.getId(), new ExternalUserMapperInputDto(
                RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, "  ", " example.com ", 0, true));

        ArgumentCaptor<ExternalUserMapper> captor = ArgumentCaptor.forClass(ExternalUserMapper.class);
        verify(repository).save(captor.capture());
        ExternalUserMapper saved = captor.getValue();
        assertEquals(DOMAIN1, saved.getDomain());
        assertEquals(Role.ROLE_USER, saved.getRole());
        assertEquals(ExternalUserMapperType.EMAIL_DOMAIN, saved.getMatcherType());
        assertNull(saved.getClaim());
        assertEquals("example.com", saved.getValue());
        assertTrue(saved.isEnabled());
    }

    @Test
    void shouldRejectMapperTargetingGlobalDomain() {
        when(domains.findDomain(GLOBAL.getId())).thenReturn(Optional.of(GLOBAL));
        when(domains.getGlobalDomain()).thenReturn(Optional.of(GLOBAL));

        ProcessingException ex = assertThrows(ProcessingException.class, () -> service.create(GLOBAL.getId(),
                new ExternalUserMapperInputDto(RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", 0, true)));
        assertTrue(ex.getMessage().contains("global"));
    }

    @Test
    void shouldRejectUnknownDomain() {
        when(domains.findDomain(404L)).thenReturn(Optional.empty());

        assertThrows(MissingElementException.class, () -> service.create(404L,
                new ExternalUserMapperInputDto(RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", 0, true)));
    }

    @Test
    void shouldRejectRoleThatCannotBeAssignedByMapper() {
        when(domains.findDomain(DOMAIN1.getId())).thenReturn(Optional.of(DOMAIN1));
        when(domains.getGlobalDomain()).thenReturn(Optional.of(GLOBAL));

        assertThrows(ProcessingException.class, () -> service.create(DOMAIN1.getId(),
                new ExternalUserMapperInputDto(RoleDto.ROLE_SYSTEM_ADMIN, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", 0, true)));
    }

    @Test
    void shouldRejectEmailDomainMatcherWithClaim() {
        when(domains.findDomain(DOMAIN1.getId())).thenReturn(Optional.of(DOMAIN1));
        when(domains.getGlobalDomain()).thenReturn(Optional.of(GLOBAL));

        assertThrows(ProcessingException.class, () -> service.create(DOMAIN1.getId(),
                new ExternalUserMapperInputDto(RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, "groups", "example.com", 0, true)));
    }

    @Test
    void shouldRejectClaimMatcherWithoutClaim() {
        when(domains.findDomain(DOMAIN1.getId())).thenReturn(Optional.of(DOMAIN1));
        when(domains.getGlobalDomain()).thenReturn(Optional.of(GLOBAL));

        assertThrows(ProcessingException.class, () -> service.create(DOMAIN1.getId(),
                new ExternalUserMapperInputDto(RoleDto.ROLE_USER, ExternalUserMapperTypeDto.CLAIM_EQUALS, " ", "example.com", 0, true)));
    }

    @Test
    void shouldRejectInvalidRegularExpression() {
        when(domains.findDomain(DOMAIN1.getId())).thenReturn(Optional.of(DOMAIN1));
        when(domains.getGlobalDomain()).thenReturn(Optional.of(GLOBAL));

        assertThrows(ProcessingException.class, () -> service.create(DOMAIN1.getId(),
                new ExternalUserMapperInputDto(RoleDto.ROLE_USER, ExternalUserMapperTypeDto.CLAIM_REGEX, "employee_id", "[invalid", 0, true)));
    }

    @Test
    void shouldRejectNegativePriority() {
        when(domains.findDomain(DOMAIN1.getId())).thenReturn(Optional.of(DOMAIN1));
        when(domains.getGlobalDomain()).thenReturn(Optional.of(GLOBAL));

        assertThrows(ProcessingException.class, () -> service.create(DOMAIN1.getId(),
                new ExternalUserMapperInputDto(RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", -1, true)));
    }

    @Test
    void shouldRejectMissingValue() {
        when(domains.findDomain(DOMAIN1.getId())).thenReturn(Optional.of(DOMAIN1));
        when(domains.getGlobalDomain()).thenReturn(Optional.of(GLOBAL));

        assertThrows(ProcessingException.class, () -> service.create(DOMAIN1.getId(),
                new ExternalUserMapperInputDto(RoleDto.ROLE_USER, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, " ", 0, true)));
    }

    @Test
    void shouldRejectMissingRole() {
        when(domains.findDomain(DOMAIN1.getId())).thenReturn(Optional.of(DOMAIN1));
        when(domains.getGlobalDomain()).thenReturn(Optional.of(GLOBAL));

        assertThrows(MissingElementException.class, () -> service.create(DOMAIN1.getId(),
                new ExternalUserMapperInputDto(null, ExternalUserMapperTypeDto.EMAIL_DOMAIN, null, "example.com", 0, true)));
    }

    private OidcUserClaims claims(Map<String, Object> claims) {
        return new OidcUserClaims("sub-1", "user@example.com", null, null, null, claims);
    }

}
