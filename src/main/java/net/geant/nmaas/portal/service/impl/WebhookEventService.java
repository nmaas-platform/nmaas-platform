package net.geant.nmaas.portal.service.impl;

import lombok.RequiredArgsConstructor;
import net.geant.nmaas.api.dto.users.UserInfoDto;
import net.geant.nmaas.api.dto.webhooks.WebhookEventDto;
import net.geant.nmaas.portal.api.exceptions.MissingElementException;
import net.geant.nmaas.portal.api.security.EncryptionService;
import net.geant.nmaas.portal.api.webhooks.WebhookEncryptionException;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.WebhookEvent;
import net.geant.nmaas.portal.persistence.entity.WebhookEventType;
import net.geant.nmaas.portal.persistence.repositories.WebhookEventRepository;
import net.geant.nmaas.portal.service.AutoWebhookTemplateService;
import net.geant.nmaas.portal.service.UserService;
import org.modelmapper.ModelMapper;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.GeneralSecurityException;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class WebhookEventService {

    private static final String WEBHOOK_EVENT_NOT_FOUND = "WebhookEvent not found.";

    private final WebhookEventRepository webhookRepository;
    private final EncryptionService encryptionService;
    private final ModelMapper modelMapper;
    private final UserService userService;
    private final AutoWebhookTemplateService templateService;

    @Transactional
    public WebhookEvent create(WebhookEventDto webhookEventDto) throws GeneralSecurityException {
        WebhookEvent webhookEvent = new WebhookEvent();
        templateService.validateTemplate(webhookEventDto.getTemplate(), WebhookEventType.from(webhookEventDto.getEventType()));
        setWebhookEvent(webhookEvent, webhookEventDto);
        return webhookRepository.save(webhookEvent);
    }

    @Transactional
    public WebhookEventDto update(WebhookEventDto webhookEventDto) throws GeneralSecurityException {
        WebhookEvent webhookEvent = webhookRepository.findById(webhookEventDto.getId())
                .orElseThrow(() -> new MissingElementException(WEBHOOK_EVENT_NOT_FOUND));
        templateService.validateTemplate(webhookEventDto.getTemplate(), WebhookEventType.from(webhookEventDto.getEventType()));
        setWebhookEvent(webhookEvent, webhookEventDto);
        webhookEvent = webhookRepository.save(webhookEvent);
        return getWebhookEventDto(webhookEvent);
    }

    @Transactional
    public WebhookEventDto update(Long domainId, WebhookEventDto webhookEventDto) throws GeneralSecurityException {
        WebhookEvent webhookEvent = webhookRepository.findByIdAndDomain_Id(webhookEventDto.getId(), domainId)
                .orElseThrow(() -> new MissingElementException(WEBHOOK_EVENT_NOT_FOUND));
        if (Objects.isNull(webhookEvent.getDomain()) || !webhookEventDto.getDomain().getId().equals(webhookEvent.getDomain().getId())) {
            throw new IllegalArgumentException("Can't change webhook domain");
        }
        templateService.validateTemplate(webhookEventDto.getTemplate(), WebhookEventType.from(webhookEventDto.getEventType()));
        setWebhookEvent(webhookEvent, webhookEventDto);
        webhookEvent = webhookRepository.save(webhookEvent);
        return getWebhookEventDto(webhookEvent);
    }

    private void setWebhookEvent(WebhookEvent webhookEvent, WebhookEventDto webhookEventDto) throws GeneralSecurityException {
        //domain is combined only with APPLICATION_DEPLOYMENT, APPLICATION_REMOVAL and USER_ASSIGNMENT
        if (webhookEventDto.getDomain() != null
                && Stream.of(WebhookEventType.DOMAIN_ACTION, WebhookEventType.DOMAIN_GROUP_ACTION).anyMatch(x -> WebhookEventType.from(webhookEventDto.getEventType()).equals(x))) {
            throw new IllegalArgumentException("Domain can not combine with " + webhookEventDto.getEventType());
        }

        webhookEvent.setName(webhookEventDto.getName());
        webhookEvent.setTargetUrl(webhookEventDto.getTargetUrl());
        webhookEvent.setEventType(WebhookEventType.from(webhookEventDto.getEventType()));
        webhookEvent.setTokenValue(webhookEventDto.getTokenValue() == null ? null : encryptionService.encrypt(webhookEventDto.getTokenValue()));
        webhookEvent.setAuthorizationHeader(webhookEventDto.getAuthorizationHeader());
        webhookEvent.setDomain(webhookEventDto.getDomain() != null ? new Domain(webhookEventDto.getDomain().getId()) : null);
        webhookEvent.setTemplate(webhookEventDto.getTemplate());
        webhookEvent.setNotifyOnFailure(webhookEventDto.getNotifyOnFailure() != null ? webhookEventDto.getNotifyOnFailure() : false);
        // Creator is assigned once and never overwritten: on create from the creating user, on update only
        // if the webhook has no creator yet (legacy webhooks) — the editing user becomes the owner.
        if (webhookEvent.getCreator() == null
                && webhookEventDto.getCreatedBy() != null
                && webhookEventDto.getCreatedBy().getUsername() != null) {
            userService.findByUsername(webhookEventDto.getCreatedBy().getUsername())
                    .ifPresent(webhookEvent::setCreator);
        }
    }

    public void remove(Long id) {
        WebhookEvent webhookEvent = webhookRepository.findById(id)
                .orElseThrow(() -> new MissingElementException(WEBHOOK_EVENT_NOT_FOUND));
        webhookRepository.delete(webhookEvent);
    }

    public void remove(Long domainId, Long id) {
        WebhookEvent webhookEvent = webhookRepository.findByIdAndDomain_Id(id, domainId)
                .orElseThrow(() -> new MissingElementException(WEBHOOK_EVENT_NOT_FOUND));
        webhookRepository.delete(webhookEvent);
    }

    @Transactional(readOnly = true)
    public List<WebhookEventDto> getAllWebhooks() {
        return webhookRepository.findAll().stream()
                .map(x -> {
                    try {
                        return getWebhookEventDto(x);
                    } catch (GeneralSecurityException e) {
                        throw new WebhookEncryptionException(e);
                    }
                }).toList();
    }

    @Transactional(readOnly = true)
    public Page<WebhookEventDto> getAllWebhooks(Pageable pageable, String searchValue) {
        if (searchValue == null || searchValue.isEmpty()) {
            return webhookRepository.findAll(pageable).map(x -> {
                try {
                    return getWebhookEventDto(x);
                } catch (GeneralSecurityException e) {
                    throw new WebhookEncryptionException(e);
                }
            });
        } else {
            return webhookRepository.findByNameContaining(searchValue, pageable).map(x -> {
                try {
                    return getWebhookEventDto(x);
                } catch (GeneralSecurityException e) {
                    throw new WebhookEncryptionException(e);
                }
            });
        }
    }

    @Transactional(readOnly = true)
    public Page<WebhookEventDto> getAllWebhooks(Long domainId, Pageable pageable, String searchValue) {
        if (searchValue == null || searchValue.isEmpty()) {
            return webhookRepository.findAllByDomainId(domainId, pageable).map(x -> {
                try {
                    return getWebhookEventDto(x);
                } catch (GeneralSecurityException e) {
                    throw new WebhookEncryptionException(e);
                }
            });
        } else {
            return webhookRepository.findAllByDomainIdAndNameContaining(domainId, searchValue, pageable).map(x -> {
                try {
                    return getWebhookEventDto(x);
                } catch (GeneralSecurityException e) {
                    throw new WebhookEncryptionException(e);
                }
            });
        }
    }

    @Transactional(readOnly = true)
    public List<WebhookEventDto> getAllWebhooks(Long domainId) {
        return webhookRepository.findByDomain_Id(domainId).stream()
                .map(x -> {
                    try {
                        return getWebhookEventDto(x);
                    } catch (GeneralSecurityException e) {
                        throw new WebhookEncryptionException(e);
                    }
                }).toList();
    }

    @Transactional(readOnly = true)
    public WebhookEventDto getById(Long id) throws GeneralSecurityException {
        WebhookEvent event = webhookRepository.findById(id)
                .orElseThrow(() -> new MissingElementException(String.format("WebhookEventType with id: %d cannot be found", id)));
        return getWebhookEventDto(event);
    }

    @Transactional(readOnly = true)
    public WebhookEventDto getById(Long domainId, Long id) throws GeneralSecurityException {
        WebhookEvent event = webhookRepository.findByIdAndDomain_Id(id, domainId)
                .orElseThrow(() -> new MissingElementException(String.format("WebhookEventType with id: %d cannot be found", id)));
        return getWebhookEventDto(event);
    }

    private WebhookEventDto getWebhookEventDto(WebhookEvent event) throws GeneralSecurityException {
        WebhookEventDto dto = modelMapper.map(event, WebhookEventDto.class);
        dto.setTokenValue(event.getTokenValue() == null ? null : encryptionService.decrypt(event.getTokenValue()));
        // ModelMapper cannot map 'creator' (entity) to 'createdBy' (dto) by name — map it explicitly
        dto.setCreatedBy(event.getCreator() == null ? null : modelMapper.map(event.getCreator(), UserInfoDto.class));
        return dto;
    }

}
