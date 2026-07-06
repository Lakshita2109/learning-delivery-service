package com.xebia.lms.learningdelivery.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds {@code app.cache.*} — per-cache-name TTLs for the explicit Redis
 * caching layer described in the architecture (enrollment checks and the
 * published content tree). Signed-URL issuance is deliberately never
 * cached and therefore has no property here (architecture §14).
 */
@ConfigurationProperties(prefix = "app.cache")
public record CacheProperties(
        long enrollmentTtlSeconds,
        long contentTreeTtlSeconds
) {
}
