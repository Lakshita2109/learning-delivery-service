package com.xebia.lms.learningdelivery.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables Spring's task-scheduling infrastructure.
 *
 * <p>Scheduled jobs in this service:
 * <ul>
 *   <li>{@link com.xebia.lms.learningdelivery.infrastructure.scheduler.PublishSchedulerJob}
 *       — auto-publishes APPROVED_SCHEDULED lessons</li>
 *   <li>{@link com.xebia.lms.learningdelivery.infrastructure.scheduler.IdempotencyKeyCleanupJob}
 *       — purges expired idempotency key rows</li>
 * </ul>
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
    // Configuration is applied via application.yml scheduler.* properties
}
