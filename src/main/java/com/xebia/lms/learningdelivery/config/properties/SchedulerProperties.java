package com.xebia.lms.learningdelivery.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds {@code app.scheduler.*} — thread pool sizing for {@code @Scheduled}
 * jobs (e.g. the future publish-scheduling sweep, outbox relay polling).
 */
@ConfigurationProperties(prefix = "app.scheduler")
public record SchedulerProperties(int poolSize) {
}
