package com.xebia.lms.learningdelivery.application.port;

import java.util.Optional;
import java.util.UUID;

/**
 * Output port for cache operations.
 * Implemented by {@link com.xebia.lms.learningdelivery.infrastructure.cache.RedisCacheAdapter}.
 */
public interface CachePort {

    /** Caches an enrollment check result for the given learner+course pair. */
    void putEnrollment(UUID learnerId, UUID courseId, boolean enrolled);

    /** Returns a cached enrollment result; empty means cache miss. */
    Optional<Boolean> getEnrollment(UUID learnerId, UUID courseId);

    /** Evicts the enrollment cache entry on unenrollment events. */
    void evictEnrollment(UUID learnerId, UUID courseId);

    /** Evicts all content tree cache entries for a course. */
    void evictContentTree(UUID courseReferenceId);

    /** Evicts cached module data. */
    void evictModule(UUID moduleId);

    /** Evicts cached lesson data. */
    void evictLesson(UUID lessonId);
}
