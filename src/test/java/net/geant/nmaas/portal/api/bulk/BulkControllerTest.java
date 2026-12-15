package net.geant.nmaas.portal.api.bulk;

import net.geant.nmaas.api.dto.bulks.BulkDeploymentBaseDto;
import net.geant.nmaas.portal.api.exceptions.MissingElementException;
import net.geant.nmaas.portal.persistence.entity.BulkDeployment;
import net.geant.nmaas.portal.persistence.entity.BulkType;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.Role;
import net.geant.nmaas.portal.persistence.entity.UserRole;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.persistence.repositories.BulkDeploymentRepository;
import net.geant.nmaas.portal.service.BulkApplicationService;
import net.geant.nmaas.portal.service.BulkCsvProcessor;
import net.geant.nmaas.portal.service.BulkDomainService;
import net.geant.nmaas.portal.service.UserService;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.dao.PermissionDeniedDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.security.Principal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class BulkControllerTest {

    private final BulkCsvProcessor bulkCsvProcessor = mock(BulkCsvProcessor.class);
    private final BulkDomainService bulkDomainService = mock(BulkDomainService.class);
    private final BulkApplicationService bulkApplicationService = mock(BulkApplicationService.class);

    private final BulkDeploymentRepository bulkDeploymentRepository = mock(BulkDeploymentRepository.class);
    private final UserService userService = mock(UserService.class);
    private final Principal principalMock = mock(Principal.class);

    private final ModelMapper modelMapper = new ModelMapper();

    private final BulkController bulkController = new BulkController(bulkCsvProcessor, bulkDomainService, bulkApplicationService,
            bulkDeploymentRepository, userService, modelMapper);

    @Test
    void shouldHandleIncorrectFileFormatForBulkDomainRequest() {
        MultipartFile file = new MockMultipartFile("test.txt", "test.txt", "text/plain", "invalid content".getBytes());
        when(bulkCsvProcessor.isCSVFormat(any())).thenReturn(false);

        ResponseEntity<BulkDeploymentBaseDto> response = bulkController.uploadDomains(principalMock, file);

        verifyNoInteractions(bulkDomainService);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void shouldProcessBulkDomainRequest() {
        MultipartFile file = new MockMultipartFile("test.csv", "test.csv", "text/csv", "content".getBytes());
        when(bulkCsvProcessor.isCSVFormat(any())).thenReturn(true);
        when(userService.findByUsername("user")).thenReturn(Optional.of(new User("user")));
        when(principalMock.getName()).thenReturn("user");

        ResponseEntity<BulkDeploymentBaseDto> response = bulkController.uploadDomains(principalMock, file);

        verify(bulkCsvProcessor).processDomainSpecs(any());
        verify(bulkDomainService).handleBulkCreation(any(), any());
        assertEquals(HttpStatus.OK, response.getStatusCode());
    }

    @Test
    void shouldHandleIncorrectFileFormatForBulkApplicationRequest() {
        MultipartFile file = new MockMultipartFile("test.txt", "test.txt", "text/plain", "invalid content".getBytes());
        when(bulkCsvProcessor.isCSVFormat(any())).thenReturn(false);
        when(principalMock.getName()).thenReturn("user");

        ResponseEntity<BulkDeploymentBaseDto> response = bulkController.uploadApplications(principalMock, "applicationName", 2, file);

        verifyNoInteractions(bulkApplicationService);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    void shouldProcessBulkApplicationRequest() {
        MultipartFile file = new MockMultipartFile("test.csv", "test.csv", "text/csv", "content".getBytes());
        when(bulkCsvProcessor.isCSVFormat(any())).thenReturn(true);
        when(principalMock.getName()).thenReturn("user");
        when(userService.findByUsername("user")).thenReturn(Optional.of(new User("user")));

        assertThrows(MissingElementException.class, () -> bulkController.uploadApplications(principalMock, "applicationName", 2, file));
    }

    @Test
    void shouldGetDomainBulksAsGroupManager() {
        when(principalMock.getName()).thenReturn("user");
        User user = setUpMockUser("user", 10L);
        user.setRoles(List.of(new UserRole(user, new Domain(1L, "GLOBAL", "GLOBAL"), Role.ROLE_GROUP_MANAGER)));
        BulkDeployment entity = new BulkDeployment();
        entity.setType(BulkType.DOMAIN);
        entity.setCreator(user);
        entity.setDeleted(false);
        BulkDeployment other = new BulkDeployment();
        other.setType(BulkType.DOMAIN);
        other.setCreator(setUpMockUser("user2", 20L));
        other.setDeleted(false);
        when(bulkDeploymentRepository.findByType(BulkType.DOMAIN)).thenReturn(List.of(entity, other));

        assertEquals(1, Objects.requireNonNull(bulkController.getDomainDeploymentRecords(false, principalMock).getBody()).size());
    }

    @Test
    void shouldGetAppBulksAsGroupManager() {
        when(principalMock.getName()).thenReturn("user");
        User user = setUpMockUser("user", 10L);
        user.setRoles(List.of(new UserRole(user, new Domain(1L, "GLOBAL", "GLOBAL"), Role.ROLE_GROUP_MANAGER)));
        User user2 = setUpMockUser("user2", 20L);
        when(userService.findByUsername("user")).thenReturn(Optional.of(user));
        when(userService.findByUsername("user2")).thenReturn(Optional.of(user2));
        when(userService.findById(10L)).thenReturn(Optional.of(user));
        when(userService.findById(20L)).thenReturn(Optional.of(user2));
        List<BulkDeployment> bulks = new ArrayList<>();
        BulkDeployment base1 = new BulkDeployment();
        base1.setType(BulkType.APPLICATION);
        base1.setCreator(user);
        base1.setDeleted(false);
        bulks.add(base1);
        BulkDeployment base2 = new BulkDeployment();
        base2.setType(BulkType.APPLICATION);
        base2.setCreator(user2);
        base2.setDeleted(false);
        bulks.add(base2);
        when(bulkDeploymentRepository.findByType(BulkType.APPLICATION)).thenReturn(bulks);
        assertEquals(1, Objects.requireNonNull(bulkController.getAppDeploymentRecords(false, principalMock).getBody()).size());
    }

    @Test
    void shouldGetAllBulksAsSystemAdmin() {
        when(principalMock.getName()).thenReturn("admin");
        User admin = setUpMockUser("admin", 1L);
        admin.setRoles(List.of(new UserRole(admin, new Domain(1L, "GLOBAL", "GLOBAL"), Role.ROLE_SYSTEM_ADMIN)));
        User other = setUpMockUser("user2", 20L);
        BulkDeployment own = new BulkDeployment();
        own.setType(BulkType.APPLICATION);
        own.setCreator(other);
        own.setDeleted(false);
        BulkDeployment removed = new BulkDeployment();
        removed.setType(BulkType.APPLICATION);
        removed.setCreator(other);
        removed.setDeleted(true);
        when(bulkDeploymentRepository.findByType(BulkType.APPLICATION)).thenReturn(List.of(own, removed));

        // admin sees bulks of other users, including soft-removed ones when requested
        assertEquals(2, Objects.requireNonNull(bulkController.getAppDeploymentRecords(true, principalMock).getBody()).size());
        assertEquals(1, Objects.requireNonNull(bulkController.getAppDeploymentRecords(false, principalMock).getBody()).size());
    }

    @Test
    void shouldHideDeletedBulksFromGroupManagerEvenWhenDeletedRequested() {
        when(principalMock.getName()).thenReturn("user");
        User user = setUpMockUser("user", 10L);
        user.setRoles(List.of(new UserRole(user, new Domain(1L, "GLOBAL", "GLOBAL"), Role.ROLE_GROUP_MANAGER)));
        BulkDeployment removedOwn = new BulkDeployment();
        removedOwn.setType(BulkType.APPLICATION);
        removedOwn.setCreator(user);
        removedOwn.setDeleted(true);
        when(bulkDeploymentRepository.findByType(BulkType.APPLICATION)).thenReturn(List.of(removedOwn));

        // deleted records stay hidden for group managers regardless of the deleted flag
        assertEquals(0, Objects.requireNonNull(bulkController.getAppDeploymentRecords(true, principalMock).getBody()).size());
    }

    @Test
    void shouldNotRemoveNotFoundBulkDeployment() {
        when(principalMock.getName()).thenReturn("user");
        setUpMockUser("user", 10L);
        when(bulkDeploymentRepository.findById(5L)).thenReturn(Optional.empty());

        ResponseEntity<Void> response = bulkController.removeBulkDeployment(5L, false, principalMock);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void shouldRemoveBulkDeployment() {
        when(principalMock.getName()).thenReturn("user");

        BulkDeployment bulk = new BulkDeployment();
        bulk.setId(5L);
        bulk.setType(BulkType.APPLICATION);
        bulk.setCreator(setUpMockUser("user", 10L));
        bulk.setDeleted(false);
        when(bulkDeploymentRepository.findById(5L)).thenReturn(Optional.of(bulk));

        ResponseEntity<Void> response = bulkController.removeBulkDeployment(5L, false, principalMock);

        verifyNoInteractions(bulkApplicationService);
        verify(bulkDeploymentRepository).save(any());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void shouldRemoveBulkDeploymentWithApplications() {
        when(principalMock.getName()).thenReturn("user");

        BulkDeployment bulk = new BulkDeployment();
        bulk.setId(5L);
        bulk.setType(BulkType.APPLICATION);
        bulk.setCreator(setUpMockUser("user", 10L));
        bulk.setDeleted(false);
        when(bulkDeploymentRepository.findById(5L)).thenReturn(Optional.of(bulk));

        ResponseEntity<Void> response = bulkController.removeBulkDeployment(5L, true, principalMock);

        verify(bulkApplicationService).deleteAppInstancesFromBulk(bulk);
        verify(bulkDeploymentRepository).save(any());
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void shouldForbidRemovalOfBulkDeploymentForNonCreator() {
        when(principalMock.getName()).thenReturn("user");
        setUpMockUser("user", 10L);

        BulkDeployment bulk = new BulkDeployment();
        bulk.setId(5L);
        bulk.setType(BulkType.APPLICATION);
        bulk.setCreator(setUpMockUser("creator", 11L));
        bulk.setDeleted(false);
        when(bulkDeploymentRepository.findById(5L)).thenReturn(Optional.of(bulk));

        assertThrows(PermissionDeniedDataAccessException.class, () ->
                bulkController.removeBulkDeployment(5L, true, principalMock)
        );

        verifyNoInteractions(bulkApplicationService);
        verify(bulkDeploymentRepository, times(0)).save(any());
    }

    @Test
    void shouldGetBulkDeploymentRefreshedState() {
        BulkDeployment bulk = new BulkDeployment();
        bulk.setId(5L);
        bulk.setType(BulkType.APPLICATION);
        bulk.setCreator(setUpMockUser("creator", 11L));
        bulk.setDeleted(false);
        when(bulkApplicationService.updateState(5L)).thenReturn(bulk);

        ResponseEntity<BulkDeploymentBaseDto> response = bulkController.getRefreshedState(5L);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    private User setUpMockUser(String username, long id) {
        User user = new User(username);
        user.setId(id);
        when(userService.findByUsername(username)).thenReturn(Optional.of(user));
        when(userService.findById(id)).thenReturn(Optional.of(user));
        return user;
    }

}
