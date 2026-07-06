package com.xebia.lms.learningdelivery.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds {@code app.rate-limit.*} for the Bucket4j/Redis-backed rate
 * limiter (ratelimiter package). Bucket state lives in Redis, never in
 * local JVM memory, to keep the service stateless across pods.
 */
@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(
        boolean enabled,
        long capacity,
        long refillTokens,
        long refillPeriodSeconds
) {
}
