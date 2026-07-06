package com.xebia.lms.learningdelivery.infrastructure.integration.client;

import com.xebia.lms.learningdelivery.application.port.CachePort;
import com.xebia.lms.learningdelivery.application.port.EnrollmentCheckPort;
import com.xebia.lms.learningdelivery.interfaces.exception.EnrollmentCheckException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Adapter implementing {@link EnrollmentCheckPort} using the Feign {@link EnrollmentClient}
 * with Redis caching and Resilience4j circuit breaker.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EnrollmentClientAdapter implements EnrollmentCheckPort {

    private final EnrollmentClient enrollmentClient;
    private final CachePort cachePort;

    @Override
    @CircuitBreaker(name = "enrollmentClient", fallbackMethod = "enrollmentFallback")
    @Retry(name = "enrollmentClient")
    public boolean isEnrolled(UUID learnerId, UUID externalCourseId) {
        // Check cache first
        Optional<Boolean> cached = cachePort.getEnrollment(learnerId, externalCourseId);
        if (cached.isPresent()) {
            log.debug("Enrollment cache hit: learner={} course={}", learnerId, externalCourseId);
            return cached.get();
        }

        // Call Course Service
        log.debug("Checking enrollment via Course Service: learner={} course={}",
                  learnerId, externalCourseId);
        Boolean enrolled = enrollmentClient.isEnrolled(learnerId, externalCourseId);
        boolean result = Boolean.TRUE.equals(enrolled);

        // Cache the result
        cachePort.putEnrollment(learnerId, externalCourseId, result);
        return result;
    }

    /**
     * Circuit breaker fallback: fail open with an exception so controllers
     * return 503 rather than silently granting access.
     */
    private boolean enrollmentFallback(UUID learnerId, UUID externalCourseId, Throwable ex) {
        log.warn("Enrollment check failed (circuit open or timeout): learner={} course={} reason={}",
                 learnerId, externalCourseId, ex.getMessage());
        throw new EnrollmentCheckException(
                "Enrollment check service is temporarily unavailable. Please try again shortly.",
                ex);
    }
}
