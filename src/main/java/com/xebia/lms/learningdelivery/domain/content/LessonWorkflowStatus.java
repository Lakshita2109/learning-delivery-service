package com.xebia.lms.learningdelivery.domain.content;

/**
 * State machine for the lesson publication workflow (Architecture doc §13).
 *
 * <pre>
 * DRAFT ──submit──► IN_REVIEW
 * IN_REVIEW ──reject──► REJECTED ──resubmit──► IN_REVIEW
 * IN_REVIEW ──approve (no schedule)──► PUBLISHED
 * IN_REVIEW ──approve (future schedule)──► APPROVED_SCHEDULED
 * APPROVED_SCHEDULED ──scheduler tick (scheduledPublishAt &lt;= now)──► PUBLISHED
 * PUBLISHED ──unpublish──► UNPUBLISHED
 * UNPUBLISHED ──republish──► PUBLISHED
 * </pre>
 *
 * Learners only see lessons with status {@link #PUBLISHED}.
 */
public enum LessonWorkflowStatus {
    DRAFT,
    IN_REVIEW,
    REJECTED,
    APPROVED_SCHEDULED,
    PUBLISHED,
    UNPUBLISHED
}
