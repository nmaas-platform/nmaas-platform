package net.geant.nmaas.portal.service.impl;

import net.geant.nmaas.portal.api.auth.Registration;
import net.geant.nmaas.portal.api.bulk.CsvDomain;
import net.geant.nmaas.api.dto.portal.api.ConfigurationDto;
import net.geant.nmaas.portal.api.exceptions.ProcessingException;
import net.geant.nmaas.portal.api.exceptions.SignupException;
import net.geant.nmaas.portal.api.security.JWTTokenService;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.Role;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.persistence.entity.UserRole;
import net.geant.nmaas.portal.persistence.repositories.UserRepository;
import net.geant.nmaas.portal.persistence.repositories.UserRoleRepository;
import net.geant.nmaas.portal.persistence.results.UserLoginDate;
import net.geant.nmaas.portal.service.ConfigurationManager;
import net.geant.nmaas.portal.service.DomainGroupService;
import net.geant.nmaas.portal.service.UserLoginRegisterService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceImplTest {

    @Mock
    UserRepository userRepository;

    @Mock
    UserRoleRepository userRoleRepository;

    @Mock
    ConfigurationManager configurationManager;

    @Mock
    ApplicationEventPublisher eventPublisher;

    @Mock
    JWTTokenService jwtTokenService;

    @Mock
    DomainGroupService domainGroupService;

    @Mock
    UserLoginRegisterService userLoginService;

    UserServiceImpl userService;

    @BeforeEach
    void setup() {
        userService = new UserServiceImpl(userRepository, userRoleRepository, new BCryptPasswordEncoder(), configurationManager, new ModelMapper(), eventPublisher, jwtTokenService, domainGroupService, userLoginService);
        userService.setPortalAddress("portalAddress");
    }

    @Test
    void hasPrivilegeShouldReturnFalseDueToEmptyUser() {
        User user = null;
        Domain domain = new Domain("GLOBAL", "GLOBAL");
        Role role = Role.ROLE_USER;
        assertFalse(userService.hasPrivilege(user, domain, role));
    }

    @Test
    void hasPrivilegeShouldReturnFalseDueToEmptyDomain() {
        User user = new User("test", true);
        Domain domain = null;
        Role role = Role.ROLE_USER;
        assertFalse(userService.hasPrivilege(user, domain, role));
    }

    @Test
    void hasPrivilegeShouldReturnFalseDueToEmptyRole() {
        User user = new User("test", true);
        Domain domain = new Domain("GLOBAL", "GLOBAL");
        Role role = null;
        assertFalse(userService.hasPrivilege(user, domain, role));
    }

    @Test
    void hasPrivilegeShouldReturnFalseDueToEmptyUserRole() {
        User user = new User("test", true);
        Domain domain = new Domain("GLOBAL", "GLOBAL");
        Role role = Role.ROLE_USER;
        when(userRoleRepository.findByDomainAndUserAndRole(domain, user, role)).thenReturn(null);
        assertFalse(userService.hasPrivilege(user, domain, role));
    }

    @Test
    void hasPrivilegeShouldPassCorrectly() {
        User user = new User("test", true);
        Domain domain = new Domain("GLOBAL", "GLOBAL");
        Role role = Role.ROLE_USER;
        UserRole userRole = new UserRole(user, domain, role);
        when(userRoleRepository.findByDomainAndUserAndRole(domain, user, role)).thenReturn(userRole);
        assertTrue(userService.hasPrivilege(user, domain, role));
    }

    @Test
    void adminShouldUpdateData() {
        User admin = new User("admin", true);
        Domain domain = new Domain("GLOBAL", "GLOBAL");
        admin.setRoles(Collections.singletonList(new UserRole(admin, domain, Role.ROLE_SYSTEM_ADMIN)));
        when(userRepository.findByUsername(admin.getUsername())).thenReturn(Optional.of(admin));
        assertTrue(userService.canUpdateData(admin.getUsername(), Collections.singletonList(new UserRole(admin, domain, Role.ROLE_USER))));
    }

    @Test
    void domainAdminShouldUpdateDataOfUserInHisDomain() {
        User admin = new User("admin", true);
        User user = new User("test", true);
        Domain domain = new Domain("testdom", "testdom");
        admin.setRoles(Collections.singletonList(new UserRole(admin, domain, Role.ROLE_DOMAIN_ADMIN)));
        when(userRepository.findByUsername(admin.getUsername())).thenReturn(Optional.of(admin));
        assertTrue(userService.canUpdateData(admin.getUsername(), Collections.singletonList(new UserRole(user, domain, Role.ROLE_USER))));
    }

    @Test
    void domainAdminShouldNotUpdateDataOfUserNotInHisDomain() {
        User admin = new User("admin", true);
        User user = new User("test", true);
        Domain domain = new Domain("testdom", "testdom");
        Domain otherDomain = new Domain("domtest", "domtest");
        admin.setRoles(Collections.singletonList(new UserRole(admin, domain, Role.ROLE_DOMAIN_ADMIN)));
        when(userRepository.findByUsername(admin.getUsername())).thenReturn(Optional.of(admin));
        assertFalse(userService.canUpdateData(admin.getUsername(), Collections.singletonList(new UserRole(user, otherDomain, Role.ROLE_USER))));
    }

    @Test
    void userShouldNotUpdateOtherUserData() {
        User admin = new User("admin", true);
        User user = new User("test", true);
        Domain domain = new Domain("testdom", "testdom");
        admin.setRoles(Collections.singletonList(new UserRole(admin, domain, Role.ROLE_USER)));
        when(userRepository.findByUsername(admin.getUsername())).thenReturn(Optional.of(admin));
        assertFalse(userService.canUpdateData(admin.getUsername(), Collections.singletonList(new UserRole(user, domain, Role.ROLE_USER))));
    }

    @Test
    void findAllShouldReturnListWithElements() {
        User user = new User("test1", true);
        User user1 = new User("test2", true);
        User user2 = new User("test3", true);
        List<User> testList = new ArrayList<>();
        testList.add(user);
        testList.add(user1);
        testList.add(user2);
        when(userRepository.findAll()).thenReturn(testList);
        List<User> resultList = userService.findAll();
        assertEquals(3, resultList.size());
        assertEquals("test1", resultList.get(0).getUsername());
        assertEquals("test2", resultList.get(1).getUsername());
        assertEquals("test3", resultList.get(2).getUsername());
    }

    @Test
    void findByUsernameShouldReturnEmptyOptionalWhenNull() {
        assertEquals(Optional.empty(), userService.findByUsername(null));
    }

    @Test
    void findByUsernameShouldReturnUserObject() {
        User user = new User("test1", true);
        when(userRepository.findByUsername(anyString())).thenReturn(Optional.of(user));
        Optional<User> resultUser = userService.findByUsername("test");
        assertTrue(resultUser.isPresent());
        assertEquals("test1", resultUser.get().getUsername());
    }

    @Test
    void findByIdShouldReturnEmptyOptionalWhenNull() {
        assertEquals(Optional.empty(), userService.findById(null));
    }

    @Test
    void findByIdShouldReturnUserObject() {
        User user = new User("test1", true);
        when(userRepository.findById(anyLong())).thenReturn(Optional.of(user));
        Optional<User> resultUser = userService.findById((long) 0);
        assertTrue(resultUser.isPresent());
        assertEquals("test1", resultUser.get().getUsername());
    }

    @Test
    void findByExternalIdShouldReturnEmptyOptionalWhenNull() {
        assertEquals(Optional.empty(), userService.findByExternalId(null));
    }

    @Test
    void findByExternalIdShouldReturnUserObject() {
        User user = new User("test1", true);
        when(userRepository.findByExternalId(anyString())).thenReturn(Optional.of(user));
        Optional<User> resultUser = userService.findByExternalId("token");
        assertTrue(resultUser.isPresent());
        assertEquals("test1", resultUser.get().getUsername());
    }

    @Test
    void existsByUsernameCheckParamShouldThrowException() {
        assertThrows(IllegalArgumentException.class, () -> {
            userService.existsByUsername(null);
        });
    }

    @Test
    void existsByIdCheckParamShouldThrowException() {
        assertThrows(IllegalArgumentException.class, () -> {
            userService.existsById(null);
        });
    }

    @Test
    void existsByUsernameShouldThrowFalseWhenThereIsNoUserWithSpecifiedName() {
        when(userRepository.existsByUsername(anyString())).thenReturn(false);
        assertFalse(userService.existsByUsername("test1"));
    }

    @Test
    void existsByIdShouldThrowFalseWhenThereIsNoUserWithSpecifiedId() {
        when(userRepository.existsById(anyLong())).thenReturn(false);
        assertFalse(userService.existsById((long) 0));
    }

    @Test
    void existsByUsernameShouldThrowTrue() {
        when(userRepository.existsByUsername(anyString())).thenReturn(true);
        assertTrue(userService.existsByUsername("test1"));
    }

    @Test
    void existsByIdShouldThrowTrue() {
        when(userRepository.existsById(anyLong())).thenReturn(true);
        assertTrue(userService.existsById((long) 0));
    }

    @Test
    void existsByEmailShouldThrowTrue() {
        when(userRepository.existsByEmail(anyString())).thenReturn(true);
        assertTrue(userService.existsByEmail("test@test.com"));
    }

    @Test
    void existsByEmailShouldThrowFalseWhenThereIsNoUserWithSpecifiedId() {
        when(userRepository.existsByEmail(anyString())).thenReturn(false);
        assertFalse(userService.existsByEmail("test@test.com"));
    }

    @Test
    void shouldRegisterUserWithGlobalGuestRole() {
        when(userRepository.existsByUsername(anyString())).thenReturn(false);
        Registration registration = new Registration("test", "testpass", "test@test.com", "name", "surname", 1L, true, true);
        Domain domain = new Domain("GLOBAL", "GLOBAL");
        when(configurationManager.getConfiguration()).thenReturn(new ConfigurationDto(1L, false, false, "en", false, false, new ArrayList<>(), true, true, false, "0 */1 * * * ?", 2, 60, 10, "", "0 */1 * * * ?", null, 10, null, null, false, false, false, false, true, 5));
        User user = userService.register(registration, domain, null);
        verify(userRepository, times(1)).save(any());
        assertEquals(1, user.getRoles().size());
        assertEquals(Role.ROLE_GUEST, user.getRoles().getFirst().getRole());
        assertEquals(domain, user.getRoles().getFirst().getDomain());
    }

    @Test
    void shouldRegisterUserWithGlobalGuestRoleAndRoleInDomain() {
        when(userRepository.existsByUsername(anyString())).thenReturn(false);
        when(configurationManager.getConfiguration()).thenReturn(new ConfigurationDto(1L, false, false, "en", false, false, new ArrayList<>(), true, false, true, "0 */1 * * * ?", 2, 60, 10, "", "0 */1 * * * ?", null, 10, null, null, false, false, false, false, true, 5));
        Registration registration = new Registration("test", "testpass", "test@test.com", "name", "surname", 1L, true, true);
        Domain globalDomain = new Domain("GLOBAL", "GLOBAL");
        Domain domain = new Domain("Non Global", "NONGLO");
        User user = userService.register(registration, globalDomain, domain);
        verify(userRepository, times(1)).save(any());
        assertEquals(2, user.getRoles().size());
        assertEquals(globalDomain, user.getRoles().get(0).getDomain());
        assertEquals(domain, user.getRoles().get(1).getDomain());
    }

    @Test
    void shouldNotRegisterUserWhenUserAlreadyExists() {
        Registration registration = new Registration("test", "testpass", "test@test.com", "name", "surname", 1L, true, true);
        Domain domain = new Domain("GLOBAL", "GLOBAL");
        when(userRepository.existsByUsername(registration.getUsername())).thenReturn(true);
        assertThrows(SignupException.class, () -> userService.register(registration, domain, null));
    }

    @Test
    void shouldNotRegisterUserWhenUserAlreadyExistsByMail() {
        Registration registration = new Registration("test", "testpass", "test@test.com", "name", "surname", 1L, true, true);
        Domain domain = new Domain("GLOBAL", "GLOBAL");
        when(userRepository.existsByEmail(registration.getEmail())).thenReturn(true);
        assertThrows(SignupException.class, () -> userService.register(registration, domain, null));
    }

    @Test
    void updateShouldFailDueToEmptyUser() {
        assertThrows(IllegalArgumentException.class, () -> {
            userService.update(null);
        });
    }

    @Test
    void updateShouldFailDueToEmptyUserId() {
        User user = new User("test", true);
        assertThrows(IllegalArgumentException.class, () -> userService.update(user));
    }

    @Test
    void updateShouldFailDueToUserDoNotExist() {
        when(userRepository.existsById(anyLong())).thenReturn(false);
        User user = new User("test", true);
        user.setId((long) 0);
        assertThrows(ProcessingException.class, () -> userService.update(user));
    }

    @Test
    void updateShouldPassCorrectly() {
        when(userRepository.existsById(anyLong())).thenReturn(true);
        User user = new User("test", true);
        user.setId((long) 0);
        userService.update(user);
        verify(userRepository).saveAndFlush(user);
    }

    @Test
    void deleteShouldFailDueToEmptyUser() {
        assertThrows(IllegalArgumentException.class, () -> {
            userService.delete(null);
        });
    }

    @Test
    void deleteShouldFailDueToEmptyUserId() {
        User user = new User("test", true);
        assertThrows(IllegalArgumentException.class, () ->
                userService.delete(user));
    }

    @Test
    void deleteShouldPassCorrectly() {
        User user = new User("test", true);
        user.setId((long) 0);
        userService.delete(user);
        verify(userRepository).delete(user);
    }

    @Test
    void shouldDeleteById() {
        userService.deleteById(0L);
        verify(userRepository).deleteById(0L);
    }

    @Test
    void setEnabledFlagShouldChangeFlagToTrue() {
        userService.setEnabledFlag((long) 0, true);
        verify(userRepository).setEnabledFlag((long) 0, true);
    }

    @Test
    void setEnabledFlagShouldChangeFlagToFalse() {
        userService.setEnabledFlag((long) 0, false);
        verify(userRepository).setEnabledFlag((long) 0, false);
    }

    @Test
    void setTermsOfUseAcceptedFlagShouldChangeFlagToTrue() {
        userService.setTermsOfUseAcceptedFlag((long) 0, true);
        verify(userRepository).setTermsOfUseAcceptedFlag((long) 0, true);
    }

    @Test
    void setTermsOfUseAcceptedFlagShouldChangeFlagToFalse() {
        userService.setTermsOfUseAcceptedFlag((long) 0, false);
        verify(userRepository).setTermsOfUseAcceptedFlag((long) 0, false);
    }

    @Test
    void setPrivacyPolicyAcceptedFlagShouldChangeFlagToTrue() {
        userService.setPrivacyPolicyAcceptedFlag((long) 0, true);
        verify(userRepository).setPrivacyPolicyAcceptedFlag((long) 0, true);
    }

    @Test
    void setPrivacyPolicyAcceptedFlagShouldChangeFlagToFalse() {
        userService.setPrivacyPolicyAcceptedFlag((long) 0, false);
        verify(userRepository).setPrivacyPolicyAcceptedFlag((long) 0, false);
    }

    @Test
    void findAllUsersEmailWithAdminRole() {
        List<User> users = new ArrayList<>();
        List<UserRole> userRoles = new ArrayList<>();

        Domain domain = new Domain((long) 1, "test", "test");
        User user = new User("test");
        user.setFirstname("test");
        user.setLastname("test");
        user.setEmail("test1@email.com");
        UserRole userRole = new UserRole(user, domain, Role.ROLE_SYSTEM_ADMIN);
        userRoles.add(userRole);

        user.setRoles(userRoles);
        users.add(user);
        when(userRepository.findAll()).thenReturn(users);
        assertEquals(1, userService.findAllUsersWithAdminRole().size());
        assertEquals(userService.findAllUsersWithAdminRole().getFirst().getEmail(), user.getEmail());
    }

    @Test
    void registerBulkTestSSOEnable() {
        when(configurationManager.getConfiguration()).thenReturn(new ConfigurationDto(1L, false, false, "en", false, false, new ArrayList<>(), true, true, true, "0 */1 * * * ?", 2, 60, 10, "", "0 */1 * * * ?", null, 10, null, null, false, false, false, false, true, 5));

        CsvDomain csvUser = new CsvDomain();
        csvUser.setAdminUserName("test");
        csvUser.setEmail("test@email.com");
        csvUser.setSsoEnabled(true);
        Domain domain = new Domain("GLOBAL", "GLOBAL");

        userService.registerBulk(csvUser, domain, null);

        verify(userRepository, times(1)).save(any());
        verify(eventPublisher, times(1)).publishEvent(any());
    }

    @Test
    void registerBulkTestSSODisable() {
        when(configurationManager.getConfiguration()).thenReturn(new ConfigurationDto(1L, false, false, "en", false, false, new ArrayList<>(), true, true, true, "0 */1 * * * ?", 2, 60, 10, "", "0 */1 * * * ?", null, 10, null, null, false, false, false, false, true, 5));

        CsvDomain csvUser = new CsvDomain();
        csvUser.setAdminUserName("test");
        csvUser.setEmail("test@email.com");
        csvUser.setSsoEnabled(false);
        Domain domain = new Domain("GLOBAL", "GLOBAL");

        userService.registerBulk(csvUser, domain, null);

        verify(userRepository, times(1)).save(any());
        verify(eventPublisher, times(1)).publishEvent(any());
    }

    @Test
    void registerBulkTestSSODisableGlobally() {
        when(configurationManager.getConfiguration()).thenReturn(new ConfigurationDto(1L, false, false, "en", false, false, new ArrayList<>(), true, false, true, "0 */1 * * * ?", 2, 60, 10, "", "0 */1 * * * ?", null, 10, null, null, false, false, false, false, true, 5));

        CsvDomain csvUser = new CsvDomain();
        csvUser.setAdminUserName("test");
        csvUser.setEmail("test@email.com");
        csvUser.setSsoEnabled(false);
        Domain domain = new Domain("GLOBAL", "GLOBAL");

        userService.registerBulk(csvUser, domain, null);

        verify(userRepository, times(1)).save(any());
        verify(eventPublisher, times(1)).publishEvent(any());
    }

    @Test
    void registerBulkTestSSODisableGloballyMailOff() {
        when(configurationManager.getConfiguration()).thenReturn(new ConfigurationDto(1L, false, false, "en", false, false, new ArrayList<>(), true, false, false, "0 */1 * * * ?", 2, 60, 10, "", "0 */1 * * * ?", null, 10, null, null, false, false, false, false, true, 5));

        CsvDomain csvUser = new CsvDomain();
        csvUser.setAdminUserName("test");
        csvUser.setEmail("test@email.com");
        csvUser.setSsoEnabled(false);
        Domain domain = new Domain("GLOBAL", "GLOBAL");

        userService.registerBulk(csvUser, domain, null);

        verify(userRepository, times(1)).save(any());
        verify(eventPublisher, times(0)).publishEvent(any());
    }

    @Test
    void findByEmailShouldReturnUserAndThrowWhenMissing() {
        User user = new User("mailuser", true);
        when(userRepository.findByEmail("mail@test.com")).thenReturn(Optional.of(user));
        assertEquals(user, userService.findByEmail("mail@test.com"));

        when(userRepository.findByEmail("missing@test.com")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> userService.findByEmail("missing@test.com"));
    }

    @Test
    void existsByExternalIdShouldValidateInputAndDelegate() {
        assertThrows(IllegalArgumentException.class, () -> userService.existsByExternalId(null));

        when(userRepository.existsByExternalId("token")).thenReturn(true);
        assertTrue(userService.existsByExternalId("token"));
    }

    @Test
    void isAdminShouldThrowForMissingUserAndReturnForSystemAdmin() {
        when(userRepository.findByUsername("missing")).thenReturn(Optional.empty());
        assertThrows(Exception.class, () -> userService.isAdmin("missing"));

        User admin = new User("admin", true);
        Domain domain = new Domain("GLOBAL", "GLOBAL");
        admin.setRoles(List.of(new UserRole(admin, domain, Role.ROLE_SYSTEM_ADMIN)));
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));

        assertTrue(userService.isAdmin("admin"));
    }

    @Test
    void setTermsAndPrivacyByUsernameShouldUseResolvedUserIdAndThrowIfMissing() {
        User user = new User("u", true);
        user.setId(44L);
        when(userRepository.findByUsername("u")).thenReturn(Optional.of(user));

        userService.setTermsOfUseAcceptedFlagByUsername("u", true);
        userService.setPrivacyPolicyAcceptedFlagByUsername("u", false);

        verify(userRepository).setTermsOfUseAcceptedFlag(44L, true);
        verify(userRepository).setPrivacyPolicyAcceptedFlag(44L, false);

        when(userRepository.findByUsername("missing")).thenReturn(Optional.empty());
        assertThrows(UsernameNotFoundException.class, () -> userService.setTermsOfUseAcceptedFlagByUsername("missing", true));
        assertThrows(UsernameNotFoundException.class, () -> userService.setPrivacyPolicyAcceptedFlagByUsername("missing", false));
    }

    @Test
    void shouldSetLanguageAndTheme() {
        userService.setUserLanguage(1L, "pl");
        userService.setUserTheme(1L, "dark");

        verify(userRepository).setUserLanguage(1L, "pl");
        verify(userRepository).setUserThemeMode(1L, "dark");
    }

    @Test
    void isUserAdminInAnyDomainChecksShouldWorkForIdAndDomainObjects() {
        when(userRoleRepository.findRolesByDomainAndUser(1L, "john")).thenReturn(Set.of(Role.ROLE_USER));
        when(userRoleRepository.findRolesByDomainAndUser(2L, "john")).thenReturn(Set.of(Role.ROLE_DOMAIN_ADMIN));

        assertTrue(userService.isUserAdminInAnyDomainById(List.of(1L, 2L), "john"));

        Domain d1 = new Domain(1L, "d1", "d1");
        Domain d2 = new Domain(2L, "d2", "d2");
        assertTrue(userService.isUserAdminInAnyDomain(List.of(d1, d2), "john"));
    }

    @Test
    void findAllListEntryShouldMapLoginDatesForSearchAndNonSearch() {
        User user = new User("viewer", true);
        user.setId(101L);
        user.setFirstname("V");
        user.setLastname("I");
        user.setRoles(List.of());
        Page<User> page = new PageImpl<>(List.of(user), PageRequest.of(0, 10), 1);
        UserLoginDate loginDate = new UserLoginDate(101L, java.time.OffsetDateTime.now().minusDays(3), java.time.OffsetDateTime.now().minusDays(1));
        when(userLoginService.getAllFirstAndLastSuccessfulLoginDate()).thenReturn(List.of(loginDate));
        when(userRepository.findAll(PageRequest.of(0, 10))).thenReturn(page);
        when(userRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class), eq(PageRequest.of(0, 10))))
                .thenReturn(page);

        Page<?> resultNoSearch = userService.findAllListEntry(PageRequest.of(0, 10), null);
        Page<?> resultSearch = userService.findAllListEntry(PageRequest.of(0, 10), "view");

        assertEquals(1, resultNoSearch.getTotalElements());
        assertEquals(1, resultSearch.getTotalElements());
    }

    @Test
    void findAllInDomainListEntryAndGetUserRoleInDomainShouldDelegate() {
        User user = new User("domain-user", true);
        user.setId(202L);
        user.setRoles(List.of());
        Page<User> page = new PageImpl<>(List.of(user), PageRequest.of(0, 5), 1);
        when(userLoginService.getAllFirstAndLastSuccessfulLoginDate()).thenReturn(List.of());
        when(userRepository.findAllInDomain(55L, PageRequest.of(0, 5))).thenReturn(page);
        when(userRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class), eq(PageRequest.of(0, 5))))
                .thenReturn(page);
        when(userRoleRepository.findRolesByDomainAndUser(55L, 202L)).thenReturn(Set.of(Role.ROLE_USER));

        Page<?> resultNoSearch = userService.findAllInDomainListEntry(55L, PageRequest.of(0, 5), null);
        Page<?> resultSearch = userService.findAllInDomainListEntry(55L, PageRequest.of(0, 5), "domain");

        assertEquals(1, resultNoSearch.getTotalElements());
        assertEquals(1, resultSearch.getTotalElements());
        assertEquals(Role.ROLE_USER, userService.getUserRoleInDomain(202L, 55L).orElseThrow());
    }

    @Test
    void removeNotAcceptedRoleByUsernameShouldRemoveRoleAndSaveUser() {
        Domain global = new Domain("GLOBAL", "GLOBAL");
        User user = new User("testUser", true, "pass", global, Role.ROLE_USER, true, true);
        user.setNewRoles(Set.of(new UserRole(user, global, Role.ROLE_NOT_ACCEPTED)));
        when(userRepository.findByUsername("testUser")).thenReturn(Optional.of(user));

        userService.removeNotAcceptedRoleByUsername("testUser");

        assertTrue(user.getRoles().stream().noneMatch(userRole -> userRole.getRole() == Role.ROLE_NOT_ACCEPTED));
        verify(userRepository).saveAndFlush(user);
    }

    @Test
    void removeNotAcceptedRoleByUsernameShouldThrowWhenUserNotFound() {
        when(userRepository.findByUsername("missing")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> userService.removeNotAcceptedRoleByUsername("missing"));
    }

}
