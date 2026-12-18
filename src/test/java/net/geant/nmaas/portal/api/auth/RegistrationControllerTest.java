package net.geant.nmaas.portal.api.auth;

import net.geant.nmaas.api.dto.domains.DomainBaseDto;
import net.geant.nmaas.portal.api.exceptions.MissingElementException;
import net.geant.nmaas.portal.api.exceptions.SignupException;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.service.DomainService;
import net.geant.nmaas.portal.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RegistrationControllerTest {

    private static final Domain GLOBAL_DOMAIN = new Domain(1L, "global", "global", true);

    private static final Domain DOMAIN = new Domain(2L, "testdom", "testdom", true);

    private final UserService userService = mock(UserService.class);

    private final DomainService domainService = mock(DomainService.class);

    private final ModelMapper modelMapper = new ModelMapper();

    private final ApplicationEventPublisher eventPublisher = mock(ApplicationEventPublisher.class);

    private RegistrationController registrationController;

    private Registration registration;

    @BeforeEach
    void setup() {
        registration = this.createRegistration();
        registrationController = new RegistrationController(userService, domainService, modelMapper, eventPublisher);
        when(domainService.getGlobalDomain()).thenReturn(Optional.of(GLOBAL_DOMAIN));
        when(domainService.findDomain(DOMAIN.getId())).thenReturn(Optional.of(DOMAIN));
        when(userService.register(any(), any(), any())).thenReturn(new User("test"));
        when(domainService.getDomains()).thenReturn(Arrays.asList(GLOBAL_DOMAIN, DOMAIN));
    }

    @Test
    void shouldSignupWithoutAnyDomainSelected() {
        this.registrationController.signup(registration, "token");
        verify(userService, times(1)).register(any(), any(), any());
        verify(eventPublisher, times(1)).publishEvent(any());
    }

    @Test
    void shouldSignupWithSelectedDomain() {
        registration.setDomainId(DOMAIN.getId());
        this.registrationController.signup(registration, "token");
        verify(userService, times(1)).register(any(), any(), any());
        verify(eventPublisher, times(1)).publishEvent(any());
        verify(domainService, times(1)).addMemberRole(any(), any(), any());
    }

    @Test
    void shouldNotSignupWhenRegistrationIsNull() {
        assertThrows(SignupException.class, () -> {
            registrationController.signup(null, "token");
        });
    }

    @Test
    void shouldNotSignupWhenUserHasEmptyUsername() {
        registration.setUsername("");
        assertThrows(SignupException.class, () -> registrationController.signup(registration, "token"));
    }

    @Test
    void shouldNotSignupWhenUserHasEmptyPassword() {
        registration.setPassword(null);
        assertThrows(SignupException.class, () -> registrationController.signup(registration, "token"));
    }

    @Test
    void shouldNotSignupWhenUserHasEmptyMail() {
        registration.setEmail(null);
        assertThrows(SignupException.class, () -> registrationController.signup(registration, "token"));
    }

    @Test
    void shouldNotSignupWhenUserNotAcceptTermsOfUse() {
        registration.setTermsOfUseAccepted(false);
        assertThrows(SignupException.class, () -> registrationController.signup(registration, "token"));
    }

    @Test
    void shouldNotSignupWhenUserNotAcceptPrivacyPolicy() {
        registration.setPrivacyPolicyAccepted(false);
        assertThrows(SignupException.class, () -> registrationController.signup(registration, "token"));
    }

    @Test
    void shouldNotSignupWithWrongDomainId() {
        registration.setDomainId(9L);
        when(domainService.findDomain(registration.getDomainId())).thenReturn(Optional.empty());
        assertThrows(SignupException.class, () -> registrationController.signup(registration, "token"));
    }

    @Test
    void shouldNotSignupWithoutGlobalDomain() {
        when(domainService.getGlobalDomain()).thenReturn(Optional.empty());
        assertThrows(MissingElementException.class, () -> registrationController.signup(registration, "token"));
    }

    @Test
    void shouldGetDomains() {
        List<DomainBaseDto> result = registrationController.getDomains();
        assertEquals(1, result.size());
        assertEquals(DOMAIN.getCodename(), result.getFirst().getCodename());
    }

    @Test
    void shouldNotGetDomainsWhenGlobalIsMissing() {
        when(domainService.getGlobalDomain()).thenReturn(Optional.empty());
        when(domainService.getDomains()).thenReturn(Collections.singletonList(DOMAIN));
        assertThrows(MissingElementException.class, () -> registrationController.getDomains());
    }

    private Registration createRegistration() {
        Registration newRegistration = new Registration("test");
        newRegistration.setPassword("secret");
        newRegistration.setEmail("test@test.com");
        newRegistration.setTermsOfUseAccepted(true);
        newRegistration.setPrivacyPolicyAccepted(true);
        return newRegistration;
    }

}
