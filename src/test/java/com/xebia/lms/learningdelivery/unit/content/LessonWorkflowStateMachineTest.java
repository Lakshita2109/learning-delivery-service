package com.xebia.lms.learningdelivery.unit.content;

import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStateMachine;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.interfaces.exception.InvalidWorkflowTransitionException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus.*;
import static org.assertj.core.api.Assertions.*;

/**
 * Pure unit tests for {@link LessonWorkflowStateMachine} — no Spring context required.
 */
@DisplayName("LessonWorkflowStateMachine")
class LessonWorkflowStateMachineTest {

    private final LessonWorkflowStateMachine stateMachine = new LessonWorkflowStateMachine();

    // ── Valid transitions ────────────────────────────────────────────────────

    static Stream<Arguments> validTransitions() {
        return Stream.of(
            Arguments.of(DRAFT,               IN_REVIEW,          "submit for review"),
            Arguments.of(DRAFT,               PUBLISHED,          "admin direct-publish"),
            Arguments.of(IN_REVIEW,           REJECTED,           "reviewer rejects"),
            Arguments.of(IN_REVIEW,           PUBLISHED,          "approve immediately"),
            Arguments.of(IN_REVIEW,           APPROVED_SCHEDULED, "approve with schedule"),
            Arguments.of(REJECTED,            IN_REVIEW,          "author resubmits"),
            Arguments.of(APPROVED_SCHEDULED,  PUBLISHED,          "scheduler fires"),
            Arguments.of(APPROVED_SCHEDULED,  UNPUBLISHED,        "admin unpublishes scheduled"),
            Arguments.of(PUBLISHED,           UNPUBLISHED,        "unpublish"),
            Arguments.of(UNPUBLISHED,         PUBLISHED,          "republish")
        );
    }

    @ParameterizedTest(name = "{0} → {1}: {2}")
    @MethodSource("validTransitions")
    @DisplayName("valid transition returns the target status")
    void validTransition_returnsTarget(LessonWorkflowStatus from,
                                       LessonWorkflowStatus to,
                                       String description) {
        LessonWorkflowStatus result = stateMachine.transition(from, to);
        assertThat(result).isEqualTo(to);
    }

    @ParameterizedTest(name = "{0} → {1}: {2}")
    @MethodSource("validTransitions")
    @DisplayName("isValidTransition returns true for all valid transitions")
    void isValidTransition_returnsTrue(LessonWorkflowStatus from,
                                       LessonWorkflowStatus to,
                                       String description) {
        assertThat(stateMachine.isValidTransition(from, to)).isTrue();
    }

    // ── Invalid transitions ──────────────────────────────────────────────────

    static Stream<Arguments> invalidTransitions() {
        return Stream.of(
            Arguments.of(DRAFT,               APPROVED_SCHEDULED, "can't schedule from DRAFT without approval"),
            Arguments.of(DRAFT,               REJECTED,           "can't reject a DRAFT"),
            Arguments.of(DRAFT,               UNPUBLISHED,        "can't unpublish a DRAFT"),
            Arguments.of(IN_REVIEW,           DRAFT,              "no backward transition to DRAFT"),
            Arguments.of(IN_REVIEW,           UNPUBLISHED,        "can't unpublish from IN_REVIEW"),
            Arguments.of(REJECTED,            PUBLISHED,          "can't publish directly from REJECTED"),
            Arguments.of(APPROVED_SCHEDULED,  IN_REVIEW,          "can't re-review a scheduled lesson"),
            Arguments.of(PUBLISHED,           DRAFT,              "can't revert published to draft"),
            Arguments.of(PUBLISHED,           IN_REVIEW,          "can't re-review a published lesson"),
            Arguments.of(UNPUBLISHED,         DRAFT,              "can't revert to DRAFT"),
            Arguments.of(UNPUBLISHED,         IN_REVIEW,          "can't send unpublished for review")
        );
    }

    @ParameterizedTest(name = "{0} → {1}: {2}")
    @MethodSource("invalidTransitions")
    @DisplayName("invalid transition throws InvalidWorkflowTransitionException")
    void invalidTransition_throwsException(LessonWorkflowStatus from,
                                           LessonWorkflowStatus to,
                                           String description) {
        assertThatThrownBy(() -> stateMachine.transition(from, to))
                .isInstanceOf(InvalidWorkflowTransitionException.class)
                .hasMessageContaining(from.name())
                .hasMessageContaining(to.name());
    }

    @ParameterizedTest(name = "{0} → {1}: {2}")
    @MethodSource("invalidTransitions")
    @DisplayName("isValidTransition returns false for all invalid transitions")
    void isValidTransition_returnsFalse(LessonWorkflowStatus from,
                                        LessonWorkflowStatus to,
                                        String description) {
        assertThat(stateMachine.isValidTransition(from, to)).isFalse();
    }

    // ── Edge cases ───────────────────────────────────────────────────────────

    @Nested
    @DisplayName("self-transitions")
    class SelfTransitions {

        @Test
        @DisplayName("transitioning to the same status is not allowed")
        void sameStatus_isInvalid() {
            for (LessonWorkflowStatus status : LessonWorkflowStatus.values()) {
                assertThat(stateMachine.isValidTransition(status, status))
                        .as("Self-transition on %s should be invalid", status)
                        .isFalse();
            }
        }
    }
}
