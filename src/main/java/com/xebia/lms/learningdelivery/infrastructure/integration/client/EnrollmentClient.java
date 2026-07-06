package com.xebia.lms.learningdelivery.infrastructure.integration.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.UUID;

/**
 * Feign client for calling the Course Service enrollment check endpoint.
 *
 * <p>Wrapped with Resilience4j circuit breaker (see application.yml resilience4j section).
 * On circuit open, the fallback in {@link EnrollmentClientAdapter} throws
 * {@link com.xebia.lms.learningdelivery.interfaces.exception.EnrollmentCheckException}.
 */
@FeignClient(
    name = "enrollmentClient",
    url = "${app.enrollment.service-url}",
    configuration = FeignClientConfig.class
)
public interface EnrollmentClient {

    /**
     * Calls the Course Service to check if a learner is enrolled in a course.
     *
     * @param learnerId        the learner's UUID
     * @param externalCourseId the Course Service's UUID for the course
     * @return true if the learner is currently enrolled and active
     */
    @GetMapping("/api/v1/enrollments/check?learnerId={learnerId}&courseId={courseId}")
    Boolean isEnrolled(@PathVariable("learnerId") UUID learnerId,
                       @PathVariable("courseId") UUID externalCourseId);
}
