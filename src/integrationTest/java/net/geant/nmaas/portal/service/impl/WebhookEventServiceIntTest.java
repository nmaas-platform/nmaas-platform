package net.geant.nmaas.portal.service.impl;

import net.geant.nmaas.api.dto.users.UserInfoDto;
import net.geant.nmaas.api.dto.webhooks.WebhookEventDto;
import net.geant.nmaas.api.dto.webhooks.WebhookEventTypeDto;
import net.geant.nmaas.portal.persistence.entity.Role;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.persistence.entity.WebhookEvent;
import net.geant.nmaas.portal.persistence.entity.WebhookEventType;
import net.geant.nmaas.portal.persistence.repositories.UserRepository;
import net.geant.nmaas.portal.persistence.repositories.WebhookEventRepository;
import net.geant.nmaas.portal.service.DomainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.GeneralSecurityException;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration test for the webhook creator/notification fields (feature #425).
 * Exercises the real service, repositories and database — no mocks — to cover the
 * DTO → entity → DTO round trip that the unit tests cannot catch.
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest
class WebhookEventServiceIntTest {

    @Autowired
    private WebhookEventService webhookEventService;

    @Autowired
    private WebhookEventRepository webhookEventRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DomainService domainService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @AfterEach
    void cleanup() {
        webhookEventRepository.deleteAll();
        userRepository.findByUsername("webhook-creator").ifPresent(userRepository::delete);
        userRepository.findByUsername("webhook-editor").ifPresent(userRepository::delete);
    }

    @Test
    void shouldPersistCreatorAndNotifyOnFailureAndReturnThemFromDto() throws GeneralSecurityException {
        User creator = saveUser("webhook-creator");
        WebhookEventDto dto = webhookEventDto("roundtrip");
        dto.setCreatedBy(userInfo(creator));
        dto.setNotifyOnFailure(true);

        WebhookEvent created = webhookEventService.create(dto);

        WebhookEventDto returned = webhookEventService.getById(created.getId());
        assertThat(returned.getCreatedBy()).isNotNull();
        assertThat(returned.getCreatedBy().getUsername()).isEqualTo("webhook-creator");
        assertThat(returned.getNotifyOnFailure()).isTrue();

        // verify the entity columns are actually written
        transactionTemplate.executeWithoutResult(status -> {
            WebhookEvent stored = webhookEventRepository.findById(created.getId()).orElseThrow();
            assertThat(stored.getCreator()).isNotNull();
            assertThat(stored.getCreator().getId()).isEqualTo(creator.getId());
            assertThat(stored.getNotifyOnFailure()).isTrue();
        });
    }

    @Test
    void shouldNotOverwriteCreatorOnUpdate() throws GeneralSecurityException {
        User creator = saveUser("webhook-creator");
        User editor = saveUser("webhook-editor");
        WebhookEventDto dto = webhookEventDto("owned");
        dto.setCreatedBy(userInfo(creator));
        WebhookEvent created = webhookEventService.create(dto);

        WebhookEventDto update = webhookEventService.getById(created.getId());
        update.setName("owned-updated");
        update.setCreatedBy(userInfo(editor));
        WebhookEventDto updated = webhookEventService.update(update);

        assertThat(updated.getCreatedBy().getUsername()).isEqualTo("webhook-creator");
        transactionTemplate.executeWithoutResult(status ->
                assertThat(webhookEventRepository.findById(created.getId()).orElseThrow()
                        .getCreator().getId()).isEqualTo(creator.getId()));
    }

    @Test
    void shouldAssignEditingUserAsCreatorWhenWebhookHasNoCreator() throws GeneralSecurityException {
        User editor = saveUser("webhook-editor");
        Long legacyId = transactionTemplate.execute(status -> {
            WebhookEvent event = new WebhookEvent(null, "legacy", "https://example.test/legacy", WebhookEventType.DOMAIN_ACTION);
            event.setNotifyOnFailure(false);
            return webhookEventRepository.saveAndFlush(event).getId();
        });
        assertThat(legacyId).isNotNull();

        WebhookEventDto update = webhookEventService.getById(legacyId);
        assertThat(update.getCreatedBy()).isNull();
        update.setCreatedBy(userInfo(editor));
        update.setNotifyOnFailure(true);
        WebhookEventDto updated = webhookEventService.update(update);

        assertThat(updated.getCreatedBy()).isNotNull();
        assertThat(updated.getCreatedBy().getUsername()).isEqualTo("webhook-editor");
        transactionTemplate.executeWithoutResult(status -> {
            WebhookEvent stored = webhookEventRepository.findById(legacyId).orElseThrow();
            assertThat(stored.getCreator().getId()).isEqualTo(editor.getId());
            assertThat(stored.getNotifyOnFailure()).isTrue();
        });
    }

    private User saveUser(String username) {
        User user = new User(username, true, "password", domainService.getGlobalDomain().orElseThrow(), Role.ROLE_SYSTEM_ADMIN);
        user.setEmail(username + "@example.test");
        return userRepository.saveAndFlush(user);
    }

    private static UserInfoDto userInfo(User user) {
        UserInfoDto dto = new UserInfoDto();
        dto.setUsername(user.getUsername());
        return dto;
    }

    private static WebhookEventDto webhookEventDto(String name) {
        return new WebhookEventDto(null, name, "https://example.test/" + name, WebhookEventTypeDto.DOMAIN_ACTION);
    }
}
