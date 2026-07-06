package com.xebia.lms.learningdelivery.application.port;

import java.util.UUID;

/**
 * Output port for checking whether a learner is enrolled in a course.
 * Implemented by {@link com.xebia.lms.learningdelivery.infrastructure.integration.client.EnrollmentClientAdapter}.
 *
 * <p>Results are cached via {@link CachePort} with a short TTL to avoid
 * calling the Course Service on every request.
 */
public interface EnrollmentCheckPort {

    /**
     * Returns {@code true} if the given learner is currently enrolled in the course.
     *
     * <p>This call is resilience-wrapped (circuit breaker + retry). On open circuit
     * it throws {@link com.xebia.lms.learningdelivery.interfaces.exception.EnrollmentCheckException}
     * so controllers can return 503 rather than granting access by default.
     *
     * @param learnerId        The learner's UUID from the IAM Service
     * @param externalCourseId The Course Service's UUID for the course
     * @return true if enrolled
     */
    boolean isEnrolled(UUID learnerId, UUID externalCourseId);
}
