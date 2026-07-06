package com.xebia.lms.learningdelivery.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds {@code app.api.*} — the API versioning base path mandated by the
 * SDD ("All APIs are versioned under /api/v1"). Kept externalised, not
 * hardcoded, so a future v2 rollout is a configuration change at the
 * Gateway/routing layer, not a code change here.
 */
@ConfigurationProperties(prefix = "app.api")
public record ApiProperties(String basePath) {
}
