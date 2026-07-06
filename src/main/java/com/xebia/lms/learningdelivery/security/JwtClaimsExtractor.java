package com.xebia.lms.learningdelivery.security;

import com.xebia.lms.learningdelivery.constant.AppConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Extracts typed principal information from the JWT stored in the current
 * {@link org.springframework.security.core.context.SecurityContext}.
 *
 * <p>The Gateway has already validated the RS256 signature before requests reach
 * this service, so extraction here is purely claim mapping — no crypto.
 *
 * <p><strong>Never logs JWT values</strong> (SDD logging strategy §Logging).
 */
@Slf4j
@Component
public class JwtClaimsExtractor {

    /**
     * Extracts the current {@link AuthenticatedPrincipal} from the security context.
     *
     * @return the authenticated principal
     * @throws IllegalStateException if no JWT authentication is present
     */
    public AuthenticatedPrincipal currentPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            throw new IllegalStateException("No JWT authentication present in security context");
        }
        return fromJwt(jwtAuth.getToken());
    }

    /**
     * Returns the current principal wrapped in {@link Optional},
     * returning empty if the context is unauthenticated (e.g. anonymous).
     */
    public Optional<AuthenticatedPrincipal> currentPrincipalIfPresent() {
        try {
            return Optional.of(currentPrincipal());
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** Builds a principal from a pre-validated {@link Jwt}. */
    AuthenticatedPrincipal fromJwt(Jwt jwt) {
        UUID userId = extractUserId(jwt);
        String role = extractRole(jwt);
        int permissionVersion = extractPermissionVersion(jwt);
        return new AuthenticatedPrincipal(userId, role, permissionVersion);
    }

    private UUID extractUserId(Jwt jwt) {
        Object raw = jwt.getClaims().get(AppConstants.CLAIM_USER_ID);
        if (raw == null) {
            // Fall back to JWT subject
            String sub = jwt.getSubject();
            if (sub != null) {
                return UUID.fromString(sub);
            }
            throw new IllegalArgumentException("JWT missing userId and subject claims");
        }
        return raw instanceof UUID u ? u : UUID.fromString(raw.toString());
    }

    private String extractRole(Jwt jwt) {
        Object raw = jwt.getClaims().get(AppConstants.CLAIM_ROLE);
        if (raw == null) {
            // Try Spring Security's standard authorities claim
            return AppConstants.ROLE_LEARNER; // safest default
        }
        return raw.toString().toUpperCase();
    }

    private int extractPermissionVersion(Jwt jwt) {
        Object raw = jwt.getClaims().get(AppConstants.CLAIM_PERMISSION_VER);
        if (raw == null) return 0;
        return raw instanceof Number n ? n.intValue() : Integer.parseInt(raw.toString());
    }
}
