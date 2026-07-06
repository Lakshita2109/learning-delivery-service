package com.xebia.lms.learningdelivery.domain.content;

import com.xebia.lms.learningdelivery.interfaces.exception.InvalidWorkflowTransitionException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * Enforces valid {@link LessonWorkflowStatus} transitions.
 *
 * <p>This is a pure domain component with no dependencies on Spring Data or
 * external services — it is testable in isolation without any Spring context.
 *
 * <p>Valid transition graph:
 * <pre>
 * DRAFT               → IN_REVIEW         (submit for review)
 * IN_REVIEW           → REJECTED          (reviewer rejects)
 * IN_REVIEW           → PUBLISHED         (reviewer approves, no schedule)
 * IN_REVIEW           → APPROVED_SCHEDULED (reviewer approves with future date)
 * REJECTED            → IN_REVIEW         (author resubmits)
 * APPROVED_SCHEDULED  → PUBLISHED         (scheduler auto-publishes at scheduledPublishAt)
 * PUBLISHED           → UNPUBLISHED       (admin/trainer unpublishes)
 * UNPUBLISHED         → PUBLISHED         (admin/trainer republishes)
 * DRAFT               → PUBLISHED         (admin direct-publish, bypasses review)
 * </pre>
 */
@Component
public class LessonWorkflowStateMachine {

    /** Adjacency map: from → set of valid to-statuses. */
    private static final Map<LessonWorkflowStatus, Set<LessonWorkflowStatus>> TRANSITIONS =
            Map.of(
                LessonWorkflowStatus.DRAFT,
                    Set.of(LessonWorkflowStatus.IN_REVIEW, LessonWorkflowStatus.PUBLISHED),

                LessonWorkflowStatus.IN_REVIEW,
                    Set.of(LessonWorkflowStatus.REJECTED,
                           LessonWorkflowStatus.PUBLISHED,
                           LessonWorkflowStatus.APPROVED_SCHEDULED),

                LessonWorkflowStatus.REJECTED,
                    Set.of(LessonWorkflowStatus.IN_REVIEW),

                LessonWorkflowStatus.APPROVED_SCHEDULED,
                    Set.of(LessonWorkflowStatus.PUBLISHED, LessonWorkflowStatus.UNPUBLISHED),

                LessonWorkflowStatus.PUBLISHED,
                    Set.of(LessonWorkflowStatus.UNPUBLISHED),

                LessonWorkflowStatus.UNPUBLISHED,
                    Set.of(LessonWorkflowStatus.PUBLISHED)
            );

    /**
     * Validates and returns the target status if the transition is allowed.
     *
     * @param current   the lesson's current workflow status
     * @param requested the desired target status
     * @return the requested status (same as input) to allow fluent chaining
     * @throws InvalidWorkflowTransitionException if the transition is not permitted
     */
    public LessonWorkflowStatus transition(LessonWorkflowStatus current,
                                           LessonWorkflowStatus requested) {
        Set<LessonWorkflowStatus> validNext = TRANSITIONS.getOrDefault(current, Set.of());
        if (!validNext.contains(requested)) {
            throw new InvalidWorkflowTransitionException(
                    "Transition from " + current + " to " + requested + " is not permitted. "
                    + "Valid next states from " + current + ": " + validNext);
        }
        return requested;
    }

    /**
     * Returns {@code true} if the transition from {@code current} to {@code requested}
     * is valid, without throwing.
     */
    public boolean isValidTransition(LessonWorkflowStatus current,
                                     LessonWorkflowStatus requested) {
        return TRANSITIONS.getOrDefault(current, Set.of()).contains(requested);
    }
}
