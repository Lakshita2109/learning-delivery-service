package com.xebia.lms.learningdelivery.domain.shared;

/** Workflow-significant actions recorded in the delivery-scoped audit log. */
public enum AuditAction {
    PUBLISHED,
    UNPUBLISHED,
    SUBMITTED_FOR_REVIEW,
    APPROVED,
    REJECTED,
    SOFT_DELETED,
    RESTORED,
    DLQ_REPLAYED
}
