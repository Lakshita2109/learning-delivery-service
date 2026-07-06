package com.xebia.lms.learningdelivery.config;

import com.xebia.lms.learningdelivery.security.JwtClaimsExtractor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.AuditorAware;

import java.util.Optional;
import java.util.UUID;

/**
 * JPA / database configuration.
 *
 * <p>Provides the {@link AuditorAware} bean that populates the
 * {@code created_by} and {@code updated_by} columns via Spring Data Auditing.
 * The bean name {@code "auditorAware"} matches the reference in
 * {@link com.xebia.lms.learningdelivery.LearningDeliveryServiceApplication}.
 */
@Configuration
@RequiredArgsConstructor
public class DatabaseConfig {

    private final JwtClaimsExtractor jwtClaimsExtractor;

    /**
     * Returns the UUID of the currently authenticated user for audit columns.
     * Falls back to a zeroed UUID for system-initiated operations (e.g. schedulers).
     */
    @Bean
    public AuditorAware<UUID> auditorAware() {
        return () -> jwtClaimsExtractor
                .currentPrincipalIfPresent()
                .map(p -> p.userId())
                .or(() -> Optional.of(new UUID(0, 0))); // system actor
    }
}
