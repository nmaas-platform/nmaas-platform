package net.geant.nmaas.portal.api.user;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import net.geant.nmaas.api.dto.users.ExternalUserMapperDto;
import net.geant.nmaas.api.dto.users.ExternalUserMapperInputDto;
import net.geant.nmaas.portal.service.ExternalUserMapperService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Management of external user mappers: rules that grant a role in a target
 * nmaas domain to newly registered external (SSO) users whose OIDC ID token
 * claims match the configured condition.
 *
 * <p>Phase 1 exposes the endpoints to system administrators only. Extending
 * management to domain administrators (for their own domain) requires
 * replacing the role check on the domain-scoped endpoints with
 * {@code hasPermission(#domainId, 'domain', 'OWNER')} and widening the
 * portal menu visibility — the permission model already supports it.</p>
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/${nmaas.api.version:v1}")
@Tag(name = "External user mappers", description = "Rules granting nmaas domain roles to newly registered external (SSO) users based on OIDC token claims")
public class ExternalUserMappersController {

    private final ExternalUserMapperService externalUserMapperService;

    /**
     * @return all stored mappers ordered by priority (ascending)
     */
    @GetMapping("/external-mappers")
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN')")
    public List<ExternalUserMapperDto> listAll() {
        return externalUserMapperService.findAll();
    }

    /**
     * @param domainId target domain identifier
     * @return mappers of the given domain ordered by priority (ascending)
     */
    @GetMapping("/domains/{domainId}/external-mappers")
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN')")
    public List<ExternalUserMapperDto> listByDomain(@PathVariable Long domainId) {
        return externalUserMapperService.findByDomain(domainId);
    }

    /**
     * @param domainId target domain identifier
     * @param input    rule definition
     * @return created mapper
     */
    @PostMapping("/domains/{domainId}/external-mappers")
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public ExternalUserMapperDto create(@PathVariable Long domainId,
                                        @RequestBody ExternalUserMapperInputDto input) {
        return externalUserMapperService.create(domainId, input);
    }

    /**
     * @param id    mapper identifier
     * @param input rule definition; the target domain cannot be changed
     * @return updated mapper
     */
    @PutMapping("/external-mappers/{id}")
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN')")
    public ExternalUserMapperDto update(@PathVariable Long id,
                                        @RequestBody ExternalUserMapperInputDto input) {
        return externalUserMapperService.update(id, input);
    }

    /**
     * @param id mapper identifier
     */
    @DeleteMapping("/external-mappers/{id}")
    @PreAuthorize("hasRole('ROLE_SYSTEM_ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        externalUserMapperService.delete(id);
    }

}
