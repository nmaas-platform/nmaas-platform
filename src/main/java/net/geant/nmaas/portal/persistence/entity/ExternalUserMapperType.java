package net.geant.nmaas.portal.persistence.entity;

/**
 * Type of the condition evaluated against the claims of an OIDC ID token
 * when a new external (SSO) user registers.
 */
public enum ExternalUserMapperType {
    /**
     * Matches the domain part of the verified email claim (e.g. value
     * {@code xyz.edu.pl} matches {@code user@xyz.edu.pl}), case-insensitive.
     */
    EMAIL_DOMAIN,
    /**
     * Matches when the resolved claim is a scalar equal to the value.
     */
    CLAIM_EQUALS,
    /**
     * Matches when the resolved claim is a collection containing the value
     * as an element, or a string containing the value as a substring.
     */
    CLAIM_CONTAINS,
    /**
     * Matches when the resolved claim is a string fully matching the
     * regular expression given as the value.
     */
    CLAIM_REGEX
}
