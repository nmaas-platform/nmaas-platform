package net.geant.nmaas.portal.api.user;

import net.geant.nmaas.api.dto.PasswordChangeRequest;
import net.geant.nmaas.api.dto.users.RoleDto;
import net.geant.nmaas.api.dto.users.UserDto;
import net.geant.nmaas.api.dto.users.UserRequest;
import net.geant.nmaas.api.dto.users.UserRoleDto;
import net.geant.nmaas.api.dto.users.UserInfoDto;
import net.geant.nmaas.portal.api.exceptions.MissingElementException;
import net.geant.nmaas.portal.api.exceptions.ProcessingException;
import net.geant.nmaas.portal.api.security.JWTTokenService;
import net.geant.nmaas.portal.exceptions.ObjectNotFoundException;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.Role;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.persistence.repositories.UserEntryListRepository;
import net.geant.nmaas.portal.service.ApplicationInstanceService;
import net.geant.nmaas.portal.service.DomainService;
import net.geant.nmaas.portal.service.UserLoginRegisterService;
import net.geant.nmaas.portal.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.security.Principal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class UsersControllerTest {

    private static final Domain GLOBAL_DOMAIN = new Domain(1L, "global", "global", true);

    private static final Domain DOMAIN = new Domain(2L, "testdom", "testdom", true);

    private final UserService userService = mock(UserService.class);

    private final DomainService domainService = mock(DomainService.class);

    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

    private final ModelMapper modelMapper = new ModelMapper();

    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

    private UsersController usersController;

    private List<User> userList;

    private final Principal principal = mock(Principal.class);

    private final JWTTokenService jwtTokenService = mock(JWTTokenService.class);

    private final UserLoginRegisterService userLoginService = mock(UserLoginRegisterService.class);

    private final ApplicationInstanceService instanceService = mock(ApplicationInstanceService.class);

    private final UserEntryListRepository userEntryListRepository = mock(UserEntryListRepository.class);

    @BeforeEach
    void setup() {
        usersController = new UsersController(userService, domainService, modelMapper, passwordEncoder, jwtTokenService, eventPublisher, userLoginService, instanceService, userEntryListRepository);
        User tester = new User("tester", true, "test123", DOMAIN, Role.ROLE_USER);
        tester.setId(1L);
        User admin = new User("testadmin", true, "testadmin123", DOMAIN, Role.ROLE_SYSTEM_ADMIN);
        admin.setId(2L);
        userList = Arrays.asList(tester, admin);

        when(principal.getName()).thenReturn(admin.getUsername());
        when(userService.findById(userList.get(0).getId())).thenReturn(Optional.of(userList.get(0)));
        when(userService.findByUsername(userList.get(1).getUsername())).thenReturn(Optional.of(userList.get(1)));
        when(domainService.getGlobalDomain()).thenReturn(Optional.of(GLOBAL_DOMAIN));
        when(domainService.findDomain(DOMAIN.getId())).thenReturn(Optional.of(DOMAIN));
        when(userService.findAllUsersWithAdminRole()).thenReturn(new ArrayList<UserDto>() {{
            add(new UserDto(2L, "admin", true));
        }});
    }

    @Test
    void shouldReturnRoles() {
        List<Role> roles = usersController.getRoles();
        assertThat("Number of roles mismatch", roles.size() == 10);
    }

    @Test
    void shouldGetUser() {
        when(userService.findById(userList.getFirst().getId())).thenReturn(Optional.of(userList.getFirst()));
        when(userLoginService.getUserFirstAndLastSuccessfulLoginDate(userList.getFirst())).thenReturn(Optional.empty());
        UserRoleDto userRole = modelMapper.map(userList.getFirst().getRoles().getFirst(), UserRoleDto.class);
        UserDto user = (UserDto) usersController.getUser(userList.getFirst().getId(), principal);
        assertThat("Wrong username", user.getUsername().equals(userList.getFirst().getUsername()));
        assertThat("Wrong role", user.getRoles().iterator().next().getRole().equals(userRole.getRole()));
    }

    @Test
    void shouldNotRetrieveNonExistingUser() {
        Long userId = 5L;
        when(userService.findById(userId)).thenReturn(Optional.empty());
        assertThrows(MissingElementException.class, () -> usersController.getUser(userId, principal));
    }

    @Test
    void shouldReturnEmptyListWhenSearchPartNotProvided() {
        List<UserInfoDto> result = usersController.searchUser(null, null);
        assertEquals(0, result.size());
        verifyNoInteractions(userService);
    }

    @Test
    void shouldSearchUserWithSearchPart() {
        when(userService.findAll()).thenReturn(userList.stream().map(this::userWithEmail).toList());
        List<UserInfoDto> result = usersController.searchUser(userList.get(0).getUsername() + "@example.com", null);
        assertEquals(1, result.size());
        assertEquals(userList.get(0).getUsername(), result.getFirst().getUsername());
    }

    @Test
    void shouldSearchUserWithSearchPartAndDomainId() {
        when(userService.findAll()).thenReturn(userList.stream().map(this::userWithEmail).toList());
        List<UserInfoDto> result = usersController.searchUser(userList.get(0).getUsername() + "@example.com", DOMAIN.getId());
        // both fixture users are members of DOMAIN, so they are excluded
        assertEquals(0, result.size());
    }

    @Test
    void shouldReturnEmptyListWhenSearchPartNotProvidedButDomainIdGiven() {
        List<UserInfoDto> result = usersController.searchUser(null, DOMAIN.getId());
        assertEquals(0, result.size());
        verifyNoInteractions(userService);
    }

    @Test
    void shouldReturnEmptyListForGroupManagersSearchWhenSearchPartNotProvided() {
        List<UserInfoDto> result = usersController.searchGroupManagers(null);
        assertEquals(0, result.size());
        verifyNoInteractions(userService);
    }

    @Test
    void shouldSearchGroupManagersWithSearchPart() {
        User groupManager = new User("groupmanager", true, "gm123", DOMAIN, Role.ROLE_GROUP_MANAGER);
        groupManager.setId(3L);
        when(userService.findAll()).thenReturn(List.of(
                userWithEmail(userList.get(0)),
                userWithEmail(userList.get(1)),
                userWithEmail(groupManager)));
        List<UserInfoDto> result = usersController.searchGroupManagers("groupmanager@example.com");
        assertEquals(1, result.size());
        assertEquals("groupmanager", result.getFirst().getUsername());
    }

    private User userWithEmail(User user) {
        user.setEmail(user.getUsername() + "@example.com");
        return user;
    }

    @Test
    void shouldUpdateUser() {
        when(principal.getName()).thenReturn(userList.getFirst().getUsername());
        UserRequest userRequest = new UserRequest(userList.getFirst().getId(), userList.getFirst().getUsername(), userList.getFirst().getPassword());
        userRequest.setEmail("test@nmaas.net");
        userRequest.setFirstname("test");
        usersController.updateUser(userList.getFirst().getId(), userRequest, principal);
        verify(userService, times(1)).update(userList.getFirst());
    }

    @Test
    void shouldNotUpdateNonExistingUser() {
        Long userId = 5L;
        when(userService.findById(userId)).thenReturn(Optional.empty());
        UserRequest userRequest = new UserRequest(userId, "test", "pass");
        assertThrows(MissingElementException.class, () -> usersController.updateUser(userId, userRequest, principal));
    }

    @Test
    void shouldNotUpdateWithNullId() {
        Long userId = null;
        UserRequest userRequest = new UserRequest(userId, userList.getFirst().getUsername(), userList.getFirst().getPassword());
        when(userService.findById(userId)).thenReturn(Optional.empty());
        assertThrows(MissingElementException.class, () -> usersController.updateUser(userId, userRequest, principal));
    }

    @Test
    void shouldNotUpdateWithNullUserRequest() {
        Long userId = 1L;
        assertThrows(MissingElementException.class, () -> usersController.updateUser(userId, null, principal));
    }

    @Test
    void shouldNotUpdateUserWithNonUniqueEmail() {
        when(principal.getName()).thenReturn(userList.getFirst().getUsername());
        when(userService.existsByEmail(anyString())).thenReturn(true);
        UserRequest userRequest = new UserRequest(userList.getFirst().getId(), userList.getFirst().getUsername(), userList.get(0).getPassword());
        userRequest.setEmail("test@nmaas.net");
        userRequest.setFirstname("test");
        Long userId = userList.getFirst().getId();
        assertThrows(ProcessingException.class, () -> usersController.updateUser(userId, userRequest, principal));
    }

    @Test
    void shouldUpdateUserWithNullEmail() {
        when(principal.getName()).thenReturn(userList.getFirst().getUsername());
        UserRequest userRequest = new UserRequest(userList.getFirst().getId(), userList.getFirst().getUsername(), userList.getFirst().getPassword());
        userRequest.setEmail(null);
        userRequest.setFirstname("test");
        usersController.updateUser(userList.getFirst().getId(), userRequest, principal);
        verify(userService, times(1)).update(userList.getFirst());
    }

    @Test
    void shouldGetUserRoles() {
        Set<UserRoleDto> result = usersController.getUserRoles(userList.getFirst().getId());
        UserRoleDto userRole = modelMapper.map(userList.getFirst().getRoles().getFirst(), UserRoleDto.class);
        assertThat("Wrong roles set", result.iterator().next().getRole().equals(userRole.getRole()));
    }

    @Test
    void shouldNotGetUserRolesForNonExistingUser() {
        Long userId = 5L;
        when(userService.findById(userId)).thenReturn(Optional.empty());
        assertThrows(MissingElementException.class, () -> usersController.getUserRoles(userId));
    }

    @Test
    void shouldRemoveUserRoleWithGlobalDomainAndAddGuestRole() {
        UserRoleDto userRole = new UserRoleDto();
        userRole.setRole(RoleDto.ROLE_OPERATOR);
        usersController.removeUserRole(userList.getFirst().getId(), userRole, principal);
        verify(domainService, times(1)).removeMemberRole(GLOBAL_DOMAIN.getId(), userList.getFirst().getId(), Role.ROLE_OPERATOR);
        verify(domainService, times(1)).addGlobalGuestUserRoleIfMissing(userList.getFirst().getId());
    }

    @Test
    void shouldRemoveUserRoleWithNonGlobalDomain() {
        UserRoleDto userRole = new UserRoleDto();
        userRole.setRole(RoleDto.ROLE_OPERATOR);
        userRole.setDomainId(DOMAIN.getId());
        usersController.removeUserRole(userList.getFirst().getId(), userRole, principal);
        verify(domainService, times(1)).removeMemberRole(DOMAIN.getId(), userList.getFirst().getId(), Role.ROLE_OPERATOR);
    }

    @Test
    void shouldNotRemoveUserRoleWithNullRequest() {
        Long userId = userList.getFirst().getId();
        MissingElementException me = assertThrows(MissingElementException.class, () ->
                usersController.removeUserRole(userId, null, principal));

        assertEquals("userRole is null", me.getMessage());
    }

    @Test
    void shouldNotRemoveUserRoleWithNullUserRole() {
        UserRoleDto ur = new UserRoleDto();
        ur.setRole(null);
        Long userId = userList.getFirst().getId();
        MissingElementException me = assertThrows(MissingElementException.class, () ->
                usersController.removeUserRole(userId, ur, principal));

        assertEquals("Missing role", me.getMessage());
    }

    @Test
    void shouldNotRemoveUserRoleWhenUserIdIsNull() {
        Long userId = null;
        UserRoleDto userRole = new UserRoleDto();
        userRole.setRole(RoleDto.ROLE_OPERATOR);
        when(userService.findById(userId)).thenReturn(Optional.empty());
        assertThrows(MissingElementException.class, () -> usersController.removeUserRole(userId, userRole, principal));
    }

    @Test
    void shouldNotRemoveUserRoleWhenUserRoleIsNull() {
        UserRoleDto userRole = null;
        Long userId = userList.getFirst().getId();
        assertThrows(MissingElementException.class, () -> usersController.removeUserRole(userId, userRole, principal));
    }

    @Test
    void shouldNotRemoveUserRoleWithoutDomain() {
        UserRoleDto userRole = new UserRoleDto();
        userRole.setRole(RoleDto.ROLE_OPERATOR);
        when(domainService.getGlobalDomain()).thenReturn(Optional.empty());
        Long userId = userList.getFirst().getId();
        assertThrows(MissingElementException.class, () -> usersController.removeUserRole(userId, userRole, principal));
    }

    @Test
    void shouldChangePassword() {
        when(principal.getName()).thenReturn(userList.getFirst().getUsername());
        when(userService.findByUsername(userList.getFirst().getUsername())).thenReturn(Optional.of(userList.getFirst()));
        PasswordChangeRequest passwordChange = new PasswordChangeRequest(userList.getFirst().getPassword(), "test1234");
        when(passwordEncoder.matches(userList.getFirst().getPassword(), passwordChange.password())).thenReturn(true);
        usersController.changePassword(principal, passwordChange);
        verify(userService, times(1)).update(userList.getFirst());
    }

    @Test
    void shouldNotChangePasswordOnPreviousPasswordMismatch() {
        when(principal.getName()).thenReturn(userList.getFirst().getUsername());
        when(userService.findByUsername(userList.getFirst().getUsername())).thenReturn(Optional.of(userList.getFirst()));
        PasswordChangeRequest passwordChange = new PasswordChangeRequest("wrongpass", "test1234");
        when(passwordEncoder.matches(userList.getFirst().getPassword(), passwordChange.password())).thenReturn(false);
        assertThrows(ProcessingException.class, () -> usersController.changePassword(principal, passwordChange));
    }

    @Test
    void shouldGetDomainUsers() {
        Long domainId = 1L;
        when(domainService.getMembers(domainId)).thenReturn(userList);
        List<UserInfoDto> users = usersController.getDomainUsers(domainId);
        assertThat("List size mismatch", users.size() == userList.size());
    }

    @Test
    void shouldGetDomainUser() {
        Long domainId = 1L;
        Long userId = 1L;
        when(domainService.getMember(domainId, userId)).thenReturn(userList.getFirst());
        UserDto user = usersController.getDomainUser(domainId, userId);
        assertThat("User mismatch", user.getUsername().equals(userList.getFirst().getUsername()));
    }

    @Test
    void shouldNotGetDomainUserWhenDomainNotExists() {
        Long domainId = 5L;
        Long userId = 1L;
        when(domainService.getMember(domainId, userId)).thenThrow(ObjectNotFoundException.class);
        assertThrows(MissingElementException.class, () -> usersController.getDomainUser(domainId, userId));
    }

    @Test
    void shouldNotGetDomainUserWhenUserNotExist() {
        Long domainId = 1L;
        Long userId = 8L;
        when(domainService.getMember(domainId, userId)).thenThrow(ProcessingException.class);
        assertThrows(ProcessingException.class, () -> usersController.getDomainUser(domainId, userId));
    }

    @Test
    void shouldRemoveDomainUser() {
        usersController.removeDomainUser(DOMAIN.getId(), userList.getFirst().getId());
        verify(domainService, times(1)).removeMember(DOMAIN.getId(), userList.getFirst().getId());
    }

    @Test
    void shouldGetUserDomainRoles() {
        usersController.getUserRoles(DOMAIN.getId(), userList.getFirst().getId());
        verify(domainService, times(1)).getMemberRoles(DOMAIN.getId(), userList.getFirst().getId());
    }

    @Test
    void shouldAddUserRoleToCustomDomain() {
        UserRoleDto userRole = new UserRoleDto();
        userRole.setDomainId(DOMAIN.getId());
        userRole.setRole(RoleDto.ROLE_USER);

        usersController.addUserRole(DOMAIN.getId(), userList.getFirst().getId(), userRole, principal);
        verify(domainService, times(1)).addMemberRole(DOMAIN.getId(), userList.getFirst().getId(), Role.valueOf(userRole.getRole().name()));
        verify(eventPublisher, times(1)).publishEvent(any());
    }

    @Test
    void shouldAddUserRoleToGlobalDomain() {
        UserRoleDto userRole = new UserRoleDto();
        userRole.setDomainId(GLOBAL_DOMAIN.getId());
        userRole.setRole(RoleDto.ROLE_OPERATOR);
        when(domainService.findDomain(GLOBAL_DOMAIN.getId())).thenReturn(Optional.of(GLOBAL_DOMAIN));
        usersController.addUserRole(GLOBAL_DOMAIN.getId(), userList.getFirst().getId(), userRole, principal);
        verify(domainService, times(1)).addMemberRole(GLOBAL_DOMAIN.getId(), userList.getFirst().getId(), Role.valueOf(userRole.getRole().name()));

        verifyNoInteractions(eventPublisher);
    }

    @Test
    void shouldNotAddUserRoleWithNullRole() {
        Long userId = userList.getFirst().getId();
        assertThrows(MissingElementException.class, () ->
                usersController.addUserRole(GLOBAL_DOMAIN.getId(), userId, null, principal));
    }

    @Test
    void shouldNotAddUserRoleWithNullUserRole() {
        UserRoleDto userRole = new UserRoleDto();
        userRole.setRole(null);
        Long userId = userList.getFirst().getId();
        assertThrows(MissingElementException.class, () -> usersController.addUserRole(GLOBAL_DOMAIN.getId(), userId, userRole, principal));
    }

    @Test
    void shouldNotAddGlobalUserRoleInNotGlobalDomain() {
        UserRoleDto userRole = new UserRoleDto();
        userRole.setDomainId(DOMAIN.getId());
        userRole.setRole(RoleDto.ROLE_OPERATOR);
        when(domainService.findDomain(GLOBAL_DOMAIN.getId())).thenReturn(Optional.of(GLOBAL_DOMAIN));
        Long userId = userList.getFirst().getId();
        assertThrows(ProcessingException.class, () -> usersController.addUserRole(GLOBAL_DOMAIN.getId(), userId, userRole, principal));
    }

    @Test
    void shouldNotAddNonGlobalRoleToGlobalDomain() {
        UserRoleDto userRole = new UserRoleDto();
        userRole.setDomainId(GLOBAL_DOMAIN.getId());
        userRole.setRole(RoleDto.ROLE_DOMAIN_ADMIN);
        when(domainService.findDomain(GLOBAL_DOMAIN.getId())).thenReturn(Optional.of(GLOBAL_DOMAIN));
        Long userId = userList.getFirst().getId();
        assertThrows(ProcessingException.class, () -> usersController.addUserRole(GLOBAL_DOMAIN.getId(), userId, userRole, principal));
    }

    @Test
    void shouldNotAddGlobalRoleToCustomDomain() {
        UserRoleDto userRole = new UserRoleDto();
        userRole.setDomainId(DOMAIN.getId());
        userRole.setRole(RoleDto.ROLE_SYSTEM_ADMIN);
        Long userId = userList.getFirst().getId();
        assertThrows(ProcessingException.class, () -> usersController.addUserRole(GLOBAL_DOMAIN.getId(), userId, userRole, principal));
    }

    @Test
    void shouldRemoveUserRole() {
        String userRole = "ROLE_SYSTEM_ADMIN";
        usersController.removeUserRole(DOMAIN.getId(), userList.getFirst().getId(), userRole, principal);
        verify(domainService, times(1)).removeMemberRole(DOMAIN.getId(), userList.getFirst().getId(), Role.ROLE_SYSTEM_ADMIN);
        verify(eventPublisher, times(1)).publishEvent(any());
    }

    @Test
    void shouldNotConvertIncorrectStringWhenRemovingUserRole() {
        String userRole = "ROLE_WRONG";
        Long userId = userList.getFirst().getId();
        assertThrows(MissingElementException.class, () ->
                usersController.removeUserRole(DOMAIN.getId(), userId, userRole, principal));
    }

    @Test
    void shouldSetEnabledFlag() {
        usersController.setEnabledFlag(userList.getFirst().getId(), true, principal);
        verify(userService, times(1)).setEnabledFlag(userList.getFirst().getId(), true);
        verify(eventPublisher, times(1)).publishEvent(any());
    }

    @Test
    void shouldSetDisabledFlag() {
        usersController.setEnabledFlag(userList.getFirst().getId(), false, principal);
        verify(userService, times(1)).setEnabledFlag(userList.getFirst().getId(), false);
        verify(eventPublisher, times(1)).publishEvent(any());
    }

    @Test
    void shouldDeleteUser() {
        User tester = userList.getFirst();
        tester.setRoles(new ArrayList<>());
        when(instanceService.findAllByOwner(tester.getId())).thenReturn(new ArrayList<>());
        usersController.deleteUser(tester.getId());
        verify(userService, times(1)).deleteById(tester.getId());
    }

    @Test
    void shouldApplyNullsFirstForAscendingLoginDateSort() {
        Pageable input = PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, "firstLoginDate"));
        Pageable output = UsersController.withNullsFirstLoginDateSort(input);
        Sort.Order order = output.getSort().getOrderFor("firstLoginDate");
        assertThat(order, is(notNullValue()));
        assertEquals(Sort.NullHandling.NULLS_FIRST, order.getNullHandling());
    }

    @Test
    void shouldApplyNullsLastForDescendingLoginDateSort() {
        Pageable input = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "lastSuccessfulLoginDate"));
        Pageable output = UsersController.withNullsFirstLoginDateSort(input);
        Sort.Order order = output.getSort().getOrderFor("lastSuccessfulLoginDate");
        assertThat(order, is(notNullValue()));
        assertEquals(Sort.NullHandling.NULLS_LAST, order.getNullHandling());
    }

    @Test
    void shouldNotAlterNullHandlingForOtherSortProperties() {
        Pageable input = PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, "id"));
        Pageable output = UsersController.withNullsFirstLoginDateSort(input);
        Sort.Order order = output.getSort().getOrderFor("id");
        assertThat(order, is(notNullValue()));
        assertEquals(Sort.NullHandling.NATIVE, order.getNullHandling());
    }

    @Test
    void shouldLeaveUnsortedPageableUntouched() {
        Pageable input = PageRequest.of(0, 10);
        Pageable output = UsersController.withNullsFirstLoginDateSort(input);
        assertEquals(input, output);
    }

    @Test
    void shouldAcceptTermsAndRemoveNotAcceptedRole() {
        usersController.setAcceptance("tester");

        verify(userService).setTermsOfUseAcceptedFlagByUsername("tester", true);
        verify(userService).setPrivacyPolicyAcceptedFlagByUsername("tester", true);
        verify(userService).removeNotAcceptedRoleByUsername("tester");
    }

}
