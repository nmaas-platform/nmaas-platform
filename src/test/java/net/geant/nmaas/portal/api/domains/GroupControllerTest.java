package net.geant.nmaas.portal.api.domains;

import net.geant.nmaas.api.dto.Id;
import net.geant.nmaas.api.dto.applications.ApplicationStatePerDomainDto;
import net.geant.nmaas.api.dto.domains.DomainGroupBaseDto;
import net.geant.nmaas.api.dto.domains.DomainGroupDto;
import net.geant.nmaas.api.dto.users.UserInfoDto;
import net.geant.nmaas.portal.api.exceptions.ProcessingException;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.Role;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.persistence.entity.UserRole;
import net.geant.nmaas.portal.service.DomainGroupService;
import net.geant.nmaas.portal.service.DomainService;
import net.geant.nmaas.portal.service.UserService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.modelmapper.ModelMapper;

import java.nio.file.AccessDeniedException;
import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GroupControllerTest {

    private final ModelMapper modelMapper = mock(ModelMapper.class);
    private final UserService userService = mock(UserService.class);
    private final DomainService domainService = mock(DomainService.class);
    private final DomainGroupService domainGroupService = mock(DomainGroupService.class);

    private final GroupController controller = new GroupController(modelMapper, userService, domainService, domainGroupService);

    @Test
    void shouldThrowWhenCreatingExistingDomainGroup() {
        DomainGroupDto dto = new DomainGroupDto();
        dto.setName("group");
        dto.setCodename("grp");
        when(domainGroupService.existDomainGroup("group", "grp")).thenReturn(true);

        assertThrows(ProcessingException.class, () -> controller.createDomainGroup(dto));
    }

    @Test
    void shouldCreateDomainGroupAndUpdateRoles() {
        DomainGroupDto request = new DomainGroupDto();
        request.setName("group");
        request.setCodename("grp");
        DomainGroupDto created = new DomainGroupDto();
        created.setId(10L);
        when(domainGroupService.existDomainGroup("group", "grp")).thenReturn(false);
        when(domainGroupService.createDomainGroup(request)).thenReturn(created);

        Id result = controller.createDomainGroup(request);

        assertNotNull(result);
        verify(domainService).updateRolesInDomainGroupByUsers(created);
    }

    @Test
    void shouldGetBaseDomainGroupsByDefault() {
        Principal principal = () -> "admin";
        User admin = new User("admin", true);
        Domain global = new Domain(1L, "global", "global", true);
        admin.setRoles(List.of(new UserRole(admin, global, Role.ROLE_SYSTEM_ADMIN)));
        List<DomainGroupBaseDto> groups = List.of(new DomainGroupBaseDto(10L, "group", "grp", 1));
        when(userService.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(domainGroupService.getAllDomainGroups(null)).thenReturn(groups);

        List<?> result = controller.getDomainGroups(principal, false, null);

        assertEquals(groups, result);
        verify(domainGroupService).getAllDomainGroups(null);
    }

    @Test
    void shouldGetDetailedDomainGroupsWhenRequested() {
        Principal principal = () -> "admin";
        User admin = new User("admin", true);
        Domain global = new Domain(1L, "global", "global", true);
        admin.setRoles(List.of(new UserRole(admin, global, Role.ROLE_SYSTEM_ADMIN)));
        DomainGroupDto group = new DomainGroupDto(10L, "group", "grp");
        List<DomainGroupDto> groups = List.of(group);
        when(userService.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(domainGroupService.getAllDetailedDomainGroups(null)).thenReturn(groups);

        List<?> result = controller.getDomainGroups(principal, true, null);

        assertEquals(groups, result);
        verify(domainGroupService).getAllDetailedDomainGroups(null);
    }

    @Test
    void shouldDenyAccessToGroupWhenUserIsNotManagerOrSystemAdmin() {
        Principal principal = () -> "user";
        User user = new User("user", true);
        user.setRoles(List.of());
        when(userService.findByUsername("user")).thenReturn(Optional.of(user));
        UserInfoDto managerDto = new UserInfoDto();
        managerDto.setId(1L);
        managerDto.setUsername("manager");
        DomainGroupDto group = new DomainGroupDto();
        group.setManagers(List.of(managerDto));
        when(domainGroupService.getDomainGroup(10L)).thenReturn(group);

        assertThrows(AccessDeniedException.class, () -> controller.getDomainGroup(10L, principal));
    }

    @Test
    void shouldAddDomainsToGroupByIds() {
        Domain d1 = new Domain(1L, "d1", "d1", true);
        Domain d2 = new Domain(2L, "d2", "d2", true);
        DomainGroupDto response = new DomainGroupDto();
        when(domainService.getDomains()).thenReturn(List.of(d1, d2));
        when(domainGroupService.addDomainsToGroup(List.of(d2), 10L)).thenReturn(response);

        DomainGroupDto result = controller.addDomainsToGroup(10L, List.of(2L));

        assertEquals(response, result);
    }

    @Test
    void shouldThrowWhenDeletingDomainFromGroupAndDomainMissing() {
        when(domainService.findDomain(99L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> controller.deleteDomainFromGroup(10L, 99L));
    }

    @Test
    void shouldEnableAndDisableGroupApplications() throws AccessDeniedException {
        Principal principal = () -> "admin";
        User admin = new User("admin", true);
        Domain global = new Domain(1L, "global", "global", true);
        admin.setRoles(List.of(new UserRole(admin, global, Role.ROLE_SYSTEM_ADMIN)));
        when(userService.findByUsername("admin")).thenReturn(Optional.of(admin));

        ApplicationStatePerDomainDto appState1 = mock(ApplicationStatePerDomainDto.class);
        ApplicationStatePerDomainDto appState2 = mock(ApplicationStatePerDomainDto.class);
        when(appState1.getApplicationBaseId()).thenReturn(1L);
        when(appState2.getApplicationBaseId()).thenReturn(2L);

        DomainGroupDto group = new DomainGroupDto();
        group.setManagers(List.of());
        group.setApplicationStatePerDomain(List.of(appState1, appState2));
        when(domainGroupService.getDomainGroup(55L)).thenReturn(group);
        when(domainGroupService.updateDomainGroup(55L, group)).thenReturn(group);

        List<ApplicationStatePerDomainDto> enabled = controller.enableGroupApplication(55L, List.of(1L), principal);
        List<ApplicationStatePerDomainDto> disabled = controller.disableGroupApplication(55L, List.of(1L), principal);

        assertEquals(2, enabled.size());
        assertEquals(2, disabled.size());
        verify(appState1, times(1)).setEnabled(true);
        verify(appState1, times(1)).setEnabled(false);
        verify(appState2, times(0)).setEnabled(true);
        verify(appState2, times(0)).setEnabled(false);
    }

    @Test
    void shouldUpdateGroupManagers() throws AccessDeniedException {
        Principal principal = privilegedPrincipal();
        DomainGroupDto group = groupWithManagers(userInfo(1L, "manager"));
        when(domainGroupService.getDomainGroup(10L)).thenReturn(group);
        List<UserInfoDto> newManagers = List.of(userInfo(1L, "manager"), userInfo(2L, "new-manager"));
        DomainGroupDto updated = new DomainGroupDto(10L, "group", "grp");
        updated.setManagers(newManagers);
        when(domainService.updateManagers(newManagers, group)).thenReturn(updated);

        DomainGroupDto result = controller.updateDomainGroupManagers(10L, newManagers, principal);

        assertEquals(newManagers, result.getManagers());
        verify(domainService).updateManagers(newManagers, group);
    }

    @Test
    void shouldDenyUpdatingGroupManagersWithoutPrivileges() {
        Principal principal = unprivilegedPrincipal();
        DomainGroupDto group = groupWithManagers(userInfo(1L, "manager"));
        when(userService.findByUsername("user")).thenReturn(Optional.of(new User("user", true)));
        when(domainGroupService.getDomainGroup(10L)).thenReturn(group);
        List<UserInfoDto> newManagers = List.of(userInfo(2L, "new-manager"));

        assertThrows(AccessDeniedException.class,
                () -> controller.updateDomainGroupManagers(10L, newManagers, principal));
        verify(domainService, times(0)).updateManagers(newManagers, group);
    }

    @Test
    void shouldAddGroupManagers() throws AccessDeniedException {
        Principal principal = privilegedPrincipal();
        User existingManager = new User("manager");
        User newManager = new User("new-manager");
        DomainGroupDto group = groupWithManagers(userInfo(1L, "manager"));
        when(domainGroupService.getDomainGroup(10L)).thenReturn(group);
        when(userService.findById(1L)).thenReturn(Optional.of(existingManager));
        when(userService.findById(2L)).thenReturn(Optional.of(newManager));
        // both the existing manager and the newly added user are mapped to UserInfoDto
        when(modelMapper.map(any(User.class), eq(UserInfoDto.class))).thenAnswer(inv -> userInfo(2L, "new-manager"));
        ArgumentCaptor<List<UserInfoDto>> managersCaptor = ArgumentCaptor.forClass(List.class);
        DomainGroupDto updated = new DomainGroupDto(10L, "group", "grp");
        updated.setManagers(List.of(userInfo(1L, "manager"), userInfo(2L, "new-manager")));
        when(domainService.updateManagers(anyList(), eq(group))).thenReturn(updated);

        List<UserInfoDto> result = controller.addGroupManagers(List.of(2L), 10L, principal);

        assertEquals(2, result.size());
        verify(domainService).updateManagers(managersCaptor.capture(), eq(group));
        // the union of the existing manager and the newly added user is passed to updateManagers
        assertEquals(2, managersCaptor.getValue().size());
    }

    @Test
    void shouldDenyAddingGroupManagersWithoutPrivileges() {
        Principal principal = unprivilegedPrincipal();
        DomainGroupDto group = groupWithManagers(userInfo(1L, "manager"));
        when(userService.findByUsername("user")).thenReturn(Optional.of(new User("user", true)));
        when(domainGroupService.getDomainGroup(10L)).thenReturn(group);

        assertThrows(AccessDeniedException.class,
                () -> controller.addGroupManagers(List.of(2L), 10L, principal));
        verify(domainService, times(0)).updateManagers(anyList(), eq(group));
    }

    @Test
    void shouldRemoveGroupManagers() throws AccessDeniedException {
        Principal principal = privilegedPrincipal();
        DomainGroupDto group = groupWithManagers(userInfo(1L, "manager"), userInfo(2L, "other-manager"));
        when(domainGroupService.getDomainGroup(10L)).thenReturn(group);
        ArgumentCaptor<List<UserInfoDto>> managersCaptor = ArgumentCaptor.forClass(List.class);
        DomainGroupDto updated = new DomainGroupDto(10L, "group", "grp");
        updated.setManagers(List.of(userInfo(2L, "other-manager")));
        when(domainService.updateManagers(anyList(), eq(group))).thenReturn(updated);

        List<UserInfoDto> result = controller.removeGroupManagers(List.of(1L), 10L, principal);

        assertEquals(1, result.size());
        assertEquals(2L, result.getFirst().getId());
        verify(domainService).updateManagers(managersCaptor.capture(), eq(group));
        assertEquals(1, managersCaptor.getValue().size());
    }

    @Test
    void shouldDenyRemovingGroupManagersWithoutPrivileges() {
        Principal principal = unprivilegedPrincipal();
        DomainGroupDto group = groupWithManagers(userInfo(1L, "manager"));
        when(userService.findByUsername("user")).thenReturn(Optional.of(new User("user", true)));
        when(domainGroupService.getDomainGroup(10L)).thenReturn(group);

        assertThrows(AccessDeniedException.class,
                () -> controller.removeGroupManagers(List.of(1L), 10L, principal));
        verify(domainService, times(0)).updateManagers(anyList(), eq(group));
    }

    private Principal privilegedPrincipal() {
        User admin = new User("admin", true);
        Domain global = new Domain(1L, "global", "global", true);
        admin.setRoles(List.of(new UserRole(admin, global, Role.ROLE_SYSTEM_ADMIN)));
        when(userService.findByUsername("admin")).thenReturn(Optional.of(admin));
        return () -> "admin";
    }

    private Principal unprivilegedPrincipal() {
        return () -> "user";
    }

    private DomainGroupDto groupWithManagers(UserInfoDto... managers) {
        DomainGroupDto group = new DomainGroupDto(10L, "group", "grp");
        group.setManagers(new ArrayList<>(List.of(managers)));
        return group;
    }

    private UserInfoDto userInfo(Long id, String username) {
        UserInfoDto userInfo = new UserInfoDto();
        userInfo.setId(id);
        userInfo.setUsername(username);
        userInfo.setEnabled(true);
        return userInfo;
    }
}
