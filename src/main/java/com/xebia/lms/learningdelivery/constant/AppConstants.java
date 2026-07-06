package com.xebia.lms.learningdelivery.constant;

/**
 * Platform-wide constants for the Learning Delivery Service.
 */
public final class AppConstants {

    private AppConstants() {}

    public static final String API_V1 = "/api/v1";

    // JWT claim names (from IAM Service RS256 tokens)
    public static final String CLAIM_USER_ID        = "userId";
    public static final String CLAIM_ROLE           = "role";
    public static final String CLAIM_PERMISSION_VER = "permissionVersion";

    // Roles
    public static final String ROLE_ADMIN   = "ADMIN";
    public static final String ROLE_TRAINER = "TRAINER";
    public static final String ROLE_LEARNER = "LEARNER";

    // HTTP Headers (SDD LLD §3.6)
    public static final String HEADER_TRACE_ID        = "X-Trace-Id";
    public static final String HEADER_IDEMPOTENCY_KEY = "Idempotency-Key";

    // Cache names
    public static final String CACHE_ENROLLMENTS  = "enrollments";
    public static final String CACHE_CONTENT_TREE = "contentTree";
    public static final String CACHE_LESSON       = "lesson";
    public static final String CACHE_MODULE       = "module";

    // Platform error codes
    public static final String ERR_NOT_FOUND               = "RESOURCE_NOT_FOUND";
    public static final String ERR_VALIDATION              = "VALIDATION_ERROR";
    public static final String ERR_CONFLICT                = "CONFLICT";
    public static final String ERR_FORBIDDEN               = "FORBIDDEN";
    public static final String ERR_UNAUTHORIZED            = "UNAUTHORIZED";
    public static final String ERR_INVALID_WORKFLOW        = "INVALID_WORKFLOW_TRANSITION";
    public static final String ERR_IDEMPOTENCY_CONFLICT    = "IDEMPOTENCY_KEY_CONFLICT";
    public static final String ERR_ENROLLMENT_CHECK_FAILED = "ENROLLMENT_CHECK_FAILED";
    public static final String ERR_INTERNAL                = "INTERNAL_SERVER_ERROR";

    // Outbox event types
    public static final String EVENT_LESSON_PUBLISHED  = "LessonPublishedEvent";
    public static final String EVENT_LESSON_UNPUBLISHED = "LessonUnpublishedEvent";
    public static final String EVENT_LESSON_COMPLETED  = "LessonCompletedEvent";
    public static final String EVENT_MODULE_COMPLETED  = "ModuleCompletedEvent";
    public static final String EVENT_COURSE_COMPLETED  = "CourseCompletedEvent";

    // Audit actions
    public static final String AUDIT_PUBLISHED        = "PUBLISHED";
    public static final String AUDIT_UNPUBLISHED      = "UNPUBLISHED";
    public static final String AUDIT_SUBMITTED_REVIEW = "SUBMITTED_FOR_REVIEW";
    public static final String AUDIT_APPROVED         = "APPROVED";
    public static final String AUDIT_REJECTED         = "REJECTED";
    public static final String AUDIT_SOFT_DELETED     = "SOFT_DELETED";
    public static final String AUDIT_RESTORED         = "RESTORED";

    // Aggregate types
    public static final String AGGREGATE_LESSON = "LESSON";
    public static final String AGGREGATE_MODULE = "MODULE";
    public static final String AGGREGATE_COURSE = "COURSE";

    // Progress
    public static final int DEFAULT_COMPLETION_THRESHOLD_PERCENT = 90;

    // Pagination
    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE     = 100;
}
