package net.geant.nmaas.portal.service;

import net.geant.nmaas.api.dto.users.ExternalUserMapperDto;
import net.geant.nmaas.api.dto.users.ExternalUserMapperInputDto;
import net.geant.nmaas.portal.persistence.entity.User;

import java.util.List;

/**
 * Management of external user mappers and evaluation of matching rules for
 * newly registered external (SSO) users.
 *
 * <p>A mapper is a single rule: when the claims of the validated OIDC ID
 * token match the configured condition, the configured role is granted in
 * the target nmaas domain. All matching rules are applied; when several
 * matching rules target the same domain, the one with the lowest priority
 * value wins, because a user holds at most one role per domain.</p>
 */
public interface ExternalUserMapperService {

    /**
     * @return all stored mappers ordered by priority (ascending), for
     *         system administrators
     */
    List<ExternalUserMapperDto> findAll();

    /**
     * @param domainId target domain identifier
     * @return mappers of the given domain ordered by priority (ascending)
     */
    List<ExternalUserMapperDto> findByDomain(Long domainId);

    /**
     * @param domainId target domain identifier (must exist and must not be
     *                 the global domain)
     * @param input    rule definition
     * @return created mapper
     */
    ExternalUserMapperDto create(Long domainId, ExternalUserMapperInputDto input);

    /**
     * @param id    mapper identifier
     * @param input rule definition; the target domain cannot be changed
     * @return updated mapper
     */
    ExternalUserMapperDto update(Long id, ExternalUserMapperInputDto input);

    /**
     * @param id mapper identifier
     */
    void delete(Long id);

    /**
     * Evaluates all enabled mappers against the claims of the validated
     * OIDC ID token and grants the matching roles to the user. Intended for
     * accounts that have just been created during the first external login;
     * roles assigned manually by administrators are never touched.
     *
     * @param user   freshly registered user
     * @param claims validated identity claims with the full claim set
     * @return true when at least one mapper matched and roles were granted
     */
    boolean applyMatchingMappers(User user, OidcUserClaims claims);

}
