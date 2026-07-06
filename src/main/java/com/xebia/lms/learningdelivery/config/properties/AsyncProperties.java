package com.xebia.lms.learningdelivery.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Binds {@code app.async.*} — thread pool sizing for {@code @Async} work. */
@ConfigurationProperties(prefix = "app.async")
public record AsyncProperties(int corePoolSize, int maxPoolSize, int queueCapacity) {
}
