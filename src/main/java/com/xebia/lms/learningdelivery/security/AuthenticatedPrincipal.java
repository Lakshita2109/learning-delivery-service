package com.xebia.lms.learningdelivery.security;

import java.util.UUID;

/**
 * Immutable representation of an authenticated caller, extracted from a
 * validated RS256 JWT issued by the IAM Service.
 *
 * <p>Populated by {@link JwtClaimsExtractor} and stored in the
 * {@link org.springframework.security.core.context.SecurityContext} for the
 * duration of a request.
 *
 * @param userId          The authenticated user's UUID (maps to {@code userId} JWT claim).
 * @param role            The caller's role string (maps to {@code role} JWT claim).
 * @param permissionVersion The permission version counter (maps to {@code permissionVersion}).
 */
public record AuthenticatedPrincipal(
        UUID userId,
        String role,
        int permissionVersion
) {
    public boolean isAdmin()   { return "ADMIN".equalsIgnoreCase(role); }
    public boolean isTrainer() { return "TRAINER".equalsIgnoreCase(role); }
    public boolean isLearner() { return "LEARNER".equalsIgnoreCase(role); }
    public boolean isAdminOrTrainer() { return isAdmin() || isTrainer(); }
}
