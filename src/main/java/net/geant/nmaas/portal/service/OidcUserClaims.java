package net.geant.nmaas.portal.service;

import java.util.Map;

/**
 * Identity claims extracted from an OIDC ID token that has been validated
 * server-side (signature, issuer, audience and expiry).
 *
 * <p>Values in this record can be trusted, in contrast to raw request payload
 * fields provided by the client.</p>
 *
 * @param sub               subject identifier of the user at the identity provider (never null)
 * @param email             email claim (never null)
 * @param preferredUsername preferred_username claim, may be null
 * @param givenName         given_name claim, may be null
 * @param familyName        family_name claim, may be null
 * @param claims            full set of claims carried by the validated ID token
 *                          (never null once extracted by the validator); used
 *                          to evaluate external user mappers against arbitrary
 *                          claims (groups, roles, attributes) mapped by the
 *                          identity provider into the token
 */
public record OidcUserClaims(String sub,
                             String email,
                             String preferredUsername,
                             String givenName,
                             String familyName,
                             Map<String, Object> claims) {

    /**
     * Convenience constructor for callers not interested in the full claim
     * set; the {@code claims} map is left empty.
     */
    public OidcUserClaims(String sub,
                          String email,
                          String preferredUsername,
                          String givenName,
                          String familyName) {
        this(sub, email, preferredUsername, givenName, familyName, Map.of());
    }
}
