package net.geant.nmaas.portal.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Single rule that assigns a role in the target nmaas domain to newly
 * registered external (SSO) users whose OIDC ID token claims match the
 * configured condition.
 *
 * <p>All matching rules are applied, so a user may be granted roles in
 * several domains at once. When several matching rules target the same
 * domain, the rule with the lowest priority value wins — a user holds at
 * most one role per domain.</p>
 */
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Table(name = "external_user_mapper")
public class ExternalUserMapper {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Target nmaas domain the role is granted in. Never the global domain.
     */
    @ManyToOne
    @JoinColumn(name = "domain_id", nullable = false)
    private Domain domain;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(name = "matcher_type", nullable = false, length = 32)
    private ExternalUserMapperType matcherType;

    /**
     * Claim name for CLAIM_* matchers, with dot notation for nested
     * structures (e.g. {@code realm_access.roles}). Null for EMAIL_DOMAIN.
     */
    @Column(length = 128)
    private String claim;

    /**
     * Expected email domain, claim value, substring or regular expression,
     * depending on the matcher type.
     */
    @Column(name = "match_value", nullable = false, length = 255)
    private String value;

    /**
     * Rule precedence within the target domain; the lowest value wins.
     */
    @Column(nullable = false)
    private int priority;

    /**
     * Disabled rules are stored but never evaluated.
     */
    @Column(nullable = false)
    private boolean enabled;

}
