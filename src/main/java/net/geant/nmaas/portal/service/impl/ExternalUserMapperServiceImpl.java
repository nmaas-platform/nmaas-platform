package net.geant.nmaas.portal.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.geant.nmaas.api.dto.users.ExternalUserMapperDto;
import net.geant.nmaas.api.dto.users.ExternalUserMapperInputDto;
import net.geant.nmaas.api.dto.users.ExternalUserMapperTypeDto;
import net.geant.nmaas.api.dto.users.RoleDto;
import net.geant.nmaas.portal.api.exceptions.MissingElementException;
import net.geant.nmaas.portal.api.exceptions.ProcessingException;
import net.geant.nmaas.portal.exceptions.ObjectNotFoundException;
import net.geant.nmaas.portal.persistence.entity.Domain;
import net.geant.nmaas.portal.persistence.entity.ExternalUserMapper;
import net.geant.nmaas.portal.persistence.entity.ExternalUserMapperType;
import net.geant.nmaas.portal.persistence.entity.Role;
import net.geant.nmaas.portal.persistence.entity.User;
import net.geant.nmaas.portal.persistence.repositories.ExternalUserMapperRepository;
import net.geant.nmaas.portal.service.DomainService;
import net.geant.nmaas.portal.service.ExternalUserMapperService;
import net.geant.nmaas.portal.service.OidcUserClaims;
import net.geant.nmaas.portal.service.UserService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

@Service
@RequiredArgsConstructor
@Slf4j
public class ExternalUserMapperServiceImpl implements ExternalUserMapperService {

    /**
     * Roles that can be granted by a mapper in a regular (non-global) domain,
     * mirroring the restrictions of the user management API.
     */
    private static final List<Role> ALLOWED_ROLES = List.of(
            Role.ROLE_GUEST, Role.ROLE_USER, Role.ROLE_DOMAIN_ADMIN, Role.ROLE_GROUP_DOMAIN_ADMIN);

    private final ExternalUserMapperRepository repository;
    private final DomainService domains;
    private final UserService userService;

    @Override
    public List<ExternalUserMapperDto> findAll() {
        return repository.findAllByOrderByPriorityAscIdAsc().stream().map(this::toView).toList();
    }

    @Override
    public List<ExternalUserMapperDto> findByDomain(Long domainId) {
        return repository.findByDomainIdOrderByPriorityAscIdAsc(domainId).stream().map(this::toView).toList();
    }

    @Override
    @Transactional
    public ExternalUserMapperDto create(Long domainId, ExternalUserMapperInputDto input) {
        Domain domain = targetDomain(domainId);
        validate(input);
        ExternalUserMapper mapper = new ExternalUserMapper();
        mapper.setDomain(domain);
        applyInput(mapper, input);
        ExternalUserMapper saved = repository.save(mapper);
        log.info("External user mapper [{}] created for domain [{}].", saved.getId(), domain.getName());
        return toView(saved);
    }

    @Override
    @Transactional
    public ExternalUserMapperDto update(Long id, ExternalUserMapperInputDto input) {
        ExternalUserMapper mapper = findMapper(id);
        validate(input);
        applyInput(mapper, input);
        ExternalUserMapper saved = repository.save(mapper);
        log.info("External user mapper [{}] updated.", saved.getId());
        return toView(saved);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        ExternalUserMapper mapper = findMapper(id);
        repository.delete(mapper);
        log.info("External user mapper [{}] removed.", mapper.getId());
    }

    /**
     * {@inheritDoc}
     *
     * <p>Only roles of freshly registered accounts are affected: every rule
     * matching the validated claims grants its role in the target domain.
     * A user holds at most one role per domain, so when several matching
     * rules target the same domain the one with the lowest priority value
     * (id as the deterministic tie-break) wins. The default domain is set to
     * the target domain of the overall highest priority match when the user
     * has none yet.</p>
     */
    @Override
    public boolean applyMatchingMappers(User user, OidcUserClaims claims) {
        Map<Long, ExternalUserMapper> perDomain = new LinkedHashMap<>();
        for (ExternalUserMapper mapper : repository.findByEnabledTrueOrderByPriorityAscIdAsc()) {
            if (matches(mapper, claims)) {
                perDomain.putIfAbsent(mapper.getDomain().getId(), mapper);
            }
        }
        List<ExternalUserMapper> granted = new ArrayList<>();
        for (ExternalUserMapper mapper : perDomain.values()) {
            if (grantRoleSafely(mapper, user)) {
                granted.add(mapper);
            }
        }
        if (granted.isEmpty()) {
            return false;
        }
        ExternalUserMapper top = granted.getFirst();
        if (user.getDefaultDomain() == null) {
            user.setDefaultDomain(top.getDomain().getId());
            userService.update(user);
            log.info("Default domain [{}] set for user [{}] based on the highest priority external user mapper.",
                    top.getDomain().getId(), user.getUsername());
        }
        return true;
    }

    /**
     * Skips mappers whose target domain is no longer available (e.g. it has
     * been removed after the mapper was created) instead of failing the
     * registration of the external user.
     */
    private boolean grantRoleSafely(ExternalUserMapper mapper, User user) {
        try {
            domains.addMemberRole(mapper.getDomain().getId(), user.getId(), mapper.getRole());
            log.info("External user mapper [{}] granted role [{}] to user [{}] in domain [{}].",
                    mapper.getId(), mapper.getRole(), user.getUsername(), mapper.getDomain().getId());
            return true;
        } catch (ObjectNotFoundException e) {
            log.warn("Skipping external user mapper [{}]: target domain [{}] is no longer available.",
                    mapper.getId(), mapper.getDomain().getId());
            return false;
        }
    }

    private boolean matches(ExternalUserMapper mapper, OidcUserClaims claims) {
        return switch (mapper.getMatcherType()) {
            case EMAIL_DOMAIN -> matchesEmailDomain(mapper.getValue(), claims.email());
            case CLAIM_EQUALS -> matchesClaimEquals(mapper.getClaim(), mapper.getValue(), claims.claims());
            case CLAIM_CONTAINS -> matchesClaimContains(mapper.getClaim(), mapper.getValue(), claims.claims());
            case CLAIM_REGEX -> matchesClaimRegex(mapper.getClaim(), mapper.getValue(), claims.claims());
        };
    }

    /**
     * Exact, case-insensitive comparison of the domain part of the verified
     * email claim; a leading "@" in the configured value is tolerated.
     */
    private boolean matchesEmailDomain(String expected, String email) {
        String expectedDomain = normalizeEmailDomain(expected);
        if (expectedDomain == null || StringUtils.isBlank(email)) {
            return false;
        }
        int atIndex = email.lastIndexOf('@');
        if (atIndex < 0 || atIndex == email.length() - 1) {
            return false;
        }
        return expectedDomain.equalsIgnoreCase(email.substring(atIndex + 1));
    }

    private String normalizeEmailDomain(String value) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        String domain = value.trim();
        return domain.startsWith("@") ? domain.substring(1) : domain;
    }

    private boolean matchesClaimEquals(String claim, String expected, Map<String, Object> claims) {
        Object resolved = resolveClaim(claims, claim);
        if (resolved == null || resolved instanceof Collection<?> || resolved instanceof Map<?, ?>) {
            return false;
        }
        return String.valueOf(resolved).equals(expected.trim());
    }

    private boolean matchesClaimContains(String claim, String expected, Map<String, Object> claims) {
        Object resolved = resolveClaim(claims, claim);
        if (resolved == null) {
            return false;
        }
        String value = expected.trim();
        if (resolved instanceof Collection<?> collection) {
            return collection.stream()
                    .filter(Objects::nonNull)
                    .anyMatch(element -> String.valueOf(element).equals(value));
        }
        return String.valueOf(resolved).contains(value);
    }

    private boolean matchesClaimRegex(String claim, String pattern, Map<String, Object> claims) {
        Object resolved = resolveClaim(claims, claim);
        if (resolved == null || resolved instanceof Collection<?> || resolved instanceof Map<?, ?>) {
            return false;
        }
        try {
            return String.valueOf(resolved).matches(pattern.trim());
        } catch (PatternSyntaxException e) {
            log.warn("External user mapper carries an invalid regular expression [{}]: {}", pattern, e.getMessage());
            return false;
        }
    }

    /**
     * Resolves a claim by name with dot notation for nested structures
     * (e.g. {@code realm_access.roles}).
     */
    private Object resolveClaim(Map<String, Object> claims, String name) {
        if (claims == null || StringUtils.isBlank(name)) {
            return null;
        }
        Object current = claims;
        for (String part : name.trim().split("\\.")) {
            if (!(current instanceof Map<?, ?> map) || !map.containsKey(part)) {
                return null;
            }
            current = map.get(part);
        }
        return current;
    }

    private Domain targetDomain(Long domainId) {
        Domain domain = domains.findDomain(domainId)
                .orElseThrow(() -> new MissingElementException("Domain not found"));
        Domain global = domains.getGlobalDomain().orElse(null);
        if (global != null && Objects.equals(domain.getId(), global.getId())) {
            throw new ProcessingException("External user mappers cannot target the global domain");
        }
        return domain;
    }

    private ExternalUserMapper findMapper(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new MissingElementException("External user mapper not found"));
    }

    private void validate(ExternalUserMapperInputDto input) {
        if (input == null) {
            throw new MissingElementException("Empty request");
        }
        if (input.role() == null) {
            throw new MissingElementException("Missing role");
        }
        if (input.matcherType() == null) {
            throw new MissingElementException("Missing matcher type");
        }
        Role role = Role.valueOf(input.role().name());
        if (!ALLOWED_ROLES.contains(role)) {
            throw new ProcessingException("Role " + role + " cannot be assigned by an external user mapper");
        }
        if (StringUtils.isBlank(input.value())) {
            throw new ProcessingException("Missing value");
        }
        if (input.priority() < 0) {
            throw new ProcessingException("Priority must not be negative");
        }
        ExternalUserMapperType type = ExternalUserMapperType.valueOf(input.matcherType().name());
        if (type == ExternalUserMapperType.EMAIL_DOMAIN) {
            if (StringUtils.isNotBlank(input.claim())) {
                throw new ProcessingException("Claim must be empty for EMAIL_DOMAIN matcher type");
            }
        } else {
            if (StringUtils.isBlank(input.claim())) {
                throw new ProcessingException("Missing claim for " + type + " matcher type");
            }
            if (type == ExternalUserMapperType.CLAIM_REGEX) {
                assertValidRegularExpression(input.value());
            }
        }
    }

    private void assertValidRegularExpression(String value) {
        try {
            Pattern.compile(value);
        } catch (PatternSyntaxException e) {
            throw new ProcessingException("Invalid regular expression: " + e.getMessage());
        }
    }

    private void applyInput(ExternalUserMapper mapper, ExternalUserMapperInputDto input) {
        mapper.setRole(Role.valueOf(input.role().name()));
        mapper.setMatcherType(ExternalUserMapperType.valueOf(input.matcherType().name()));
        mapper.setClaim(StringUtils.trimToNull(input.claim()));
        mapper.setValue(input.value().trim());
        mapper.setPriority(input.priority());
        mapper.setEnabled(input.enabled());
    }

    private ExternalUserMapperDto toView(ExternalUserMapper mapper) {
        return new ExternalUserMapperDto(
                mapper.getId(),
                mapper.getDomain().getId(),
                mapper.getDomain().getName(),
                RoleDto.valueOf(mapper.getRole().name()),
                ExternalUserMapperTypeDto.valueOf(mapper.getMatcherType().name()),
                mapper.getClaim(),
                mapper.getValue(),
                mapper.getPriority(),
                mapper.isEnabled());
    }

}
