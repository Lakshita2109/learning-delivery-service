package com.xebia.lms.learningdelivery.unit.content;

import com.xebia.lms.learningdelivery.application.content.LessonWorkflowUseCase;
import com.xebia.lms.learningdelivery.application.port.CachePort;
import com.xebia.lms.learningdelivery.application.port.EventPublisherPort;
import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStateMachine;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.*;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.*;
import com.xebia.lms.learningdelivery.interfaces.dto.request.LessonWorkflowRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.LessonResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.InvalidWorkflowTransitionException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.LessonMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import com.xebia.lms.learningdelivery.util.JsonUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

/**
 * Unit tests for {@link LessonWorkflowUseCase}.
 *
 * <p>Uses a real {@link LessonWorkflowStateMachine} (pure domain object) and
 * mocks for all I/O dependencies. This mirrors the clean architecture intent:
 * the state machine is the domain rule enforcer, not a mock.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("LessonWorkflowUseCase")
class LessonWorkflowUseCaseTest {

    @Mock LessonJpaRepository    lessonRepository;
    @Mock AttachmentJpaRepository attachmentRepository;
    @Mock AuditLogJpaRepository  auditLogRepository;
    @Mock LessonMapper           lessonMapper;
    @Mock EventPublisherPort     eventPublisher;
    @Mock CachePort              cachePort;
    @Mock JsonUtil               jsonUtil;

    /** Real state machine — tests domain logic, not just mock calls. */
    @Spy LessonWorkflowStateMachine stateMachine = new LessonWorkflowStateMachine();

    @InjectMocks LessonWorkflowUseCase useCase;

    private UUID                  lessonId;
    private LessonJpaEntity       lesson;
    private AuthenticatedPrincipal adminPrincipal;
    private AuthenticatedPrincipal trainerPrincipal;
    private AuthenticatedPrincipal learnerPrincipal;

    @BeforeEach
    void setUp() {
        lessonId = UUID.randomUUID();

        CourseReferenceJpaEntity courseRef = CourseReferenceJpaEntity.builder()
                .id(UUID.randomUUID())
                .externalCourseId(UUID.randomUUID())
                .titleCache("Test Course")
                .slugCache("test-course")
                .publishedCache(true)
                .lastSyncedAt(Instant.now())
                .build();

        ModuleJpaEntity module = ModuleJpaEntity.builder()
                .id(UUID.randomUUID())
                .courseReference(courseRef)
                .title("Module 1")
                .displayOrder(0)
                .build();

        lesson = LessonJpaEntity.builder()
                .id(lessonId)
                .module(module)
                .title("Lesson 1")
                .lessonType(LessonType.DOCUMENT)
                .displayOrder(0)
                .workflowStatus(LessonWorkflowStatus.DRAFT)
                .build();

        adminPrincipal   = new AuthenticatedPrincipal(UUID.randomUUID(), "ADMIN",   1);
        trainerPrincipal = new AuthenticatedPrincipal(UUID.randomUUID(), "TRAINER", 1);
        learnerPrincipal = new AuthenticatedPrincipal(UUID.randomUUID(), "LEARNER", 1);

        // Default stub for JsonUtil
        given(jsonUtil.toJson(any())).willReturn("{}");

        // Default stub for mapper
        given(lessonMapper.toResponse(any(LessonJpaEntity.class), anyLong()))
                .willReturn(new LessonResponse(lessonId, module.getId(), "Lesson 1", null,
                        LessonType.DOCUMENT, 0, lesson.getWorkflowStatus(),
                        null, null, null, null, 0L, Instant.now(), Instant.now()));
    }

    // ── submitForReview ──────────────────────────────────────────────────────

    @Nested
    @DisplayName("submitForReview()")
    class SubmitForReview {

        @BeforeEach
        void stubLesson() {
            given(lessonRepository.findActiveById(lessonId)).willReturn(Optional.of(lesson));
            given(lessonRepository.save(lesson)).willReturn(lesson);
            given(attachmentRepository.countByLesson_IdAndDeletedAtIsNull(lessonId)).willReturn(0L);
        }

        @Test
        @DisplayName("transitions DRAFT → IN_REVIEW")
        void submit_fromDraft() {
            lesson.setWorkflowStatus(LessonWorkflowStatus.DRAFT);

            useCase.submitForReview(lessonId, adminPrincipal);

            assertThat(lesson.getWorkflowStatus()).isEqualTo(LessonWorkflowStatus.IN_REVIEW);
            assertThat(lesson.getReviewerComment()).isNull();
            then(lessonRepository).should().save(lesson);
        }

        @Test
        @DisplayName("transitions REJECTED → IN_REVIEW via resubmit()")
        void resubmit_fromRejected() {
            lesson.setWorkflowStatus(LessonWorkflowStatus.REJECTED);
            lesson.setReviewerComment("Needs revision");

            useCase.resubmit(lessonId, adminPrincipal);

            assertThat(lesson.getWorkflowStatus()).isEqualTo(LessonWorkflowStatus.IN_REVIEW);
            assertThat(lesson.getReviewerComment()).isNull();
        }

        @Test
        @DisplayName("throws ForbiddenException for LEARNER role")
        void submit_forbiddenForLearner() {
            assertThatThrownBy(() -> useCase.submitForReview(lessonId, learnerPrincipal))
                    .isInstanceOf(ForbiddenException.class);
            then(lessonRepository).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("throws InvalidWorkflowTransitionException for invalid state")
        void submit_invalidFromPublished() {
            lesson.setWorkflowStatus(LessonWorkflowStatus.PUBLISHED);

            assertThatThrownBy(() -> useCase.submitForReview(lessonId, adminPrincipal))
                    .isInstanceOf(InvalidWorkflowTransitionException.class);
        }
    }

    // ── approve ──────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("approve()")
    class Approve {

        @BeforeEach
        void setInReview() {
            lesson.setWorkflowStatus(LessonWorkflowStatus.IN_REVIEW);
            given(lessonRepository.findActiveById(lessonId)).willReturn(Optional.of(lesson));
            given(lessonRepository.save(lesson)).willReturn(lesson);
            given(attachmentRepository.countByLesson_IdAndDeletedAtIsNull(lessonId)).willReturn(0L);
        }

        @Test
        @DisplayName("no schedule → transitions to PUBLISHED and sets publishedAt")
        void approve_immediatePublish() {
            LessonWorkflowRequest req = new LessonWorkflowRequest(null, null);

            useCase.approve(lessonId, req, adminPrincipal);

            assertThat(lesson.getWorkflowStatus()).isEqualTo(LessonWorkflowStatus.PUBLISHED);
            assertThat(lesson.getPublishedAt()).isNotNull();
            assertThat(lesson.getScheduledPublishAt()).isNull();
            then(eventPublisher).should().publish(
                    eq("LESSON"), eq(lessonId), eq("LessonPublishedEvent"), anyString());
        }

        @Test
        @DisplayName("future schedule → transitions to APPROVED_SCHEDULED")
        void approve_withSchedule() {
            Instant future = Instant.now().plusSeconds(3600);
            LessonWorkflowRequest req = new LessonWorkflowRequest("Looks good", future);

            useCase.approve(lessonId, req, adminPrincipal);

            assertThat(lesson.getWorkflowStatus()).isEqualTo(LessonWorkflowStatus.APPROVED_SCHEDULED);
            assertThat(lesson.getScheduledPublishAt()).isEqualTo(future);
            assertThat(lesson.getPublishedAt()).isNull();
            then(eventPublisher).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("throws ForbiddenException for TRAINER role (only ADMIN can approve)")
        void approve_forbiddenForTrainer() {
            LessonWorkflowRequest req = new LessonWorkflowRequest(null, null);

            assertThatThrownBy(() -> useCase.approve(lessonId, req, trainerPrincipal))
                    .isInstanceOf(ForbiddenException.class);
        }
    }

    // ── reject ───────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("reject()")
    class Reject {

        @Test
        @DisplayName("transitions IN_REVIEW → REJECTED and records reviewer comment")
        void reject_success() {
            lesson.setWorkflowStatus(LessonWorkflowStatus.IN_REVIEW);
            given(lessonRepository.findActiveById(lessonId)).willReturn(Optional.of(lesson));
            given(lessonRepository.save(lesson)).willReturn(lesson);
            given(attachmentRepository.countByLesson_IdAndDeletedAtIsNull(lessonId)).willReturn(0L);

            LessonWorkflowRequest req = new LessonWorkflowRequest("Needs better examples", null);

            useCase.reject(lessonId, req, adminPrincipal);

            assertThat(lesson.getWorkflowStatus()).isEqualTo(LessonWorkflowStatus.REJECTED);
            assertThat(lesson.getReviewerComment()).isEqualTo("Needs better examples");
        }
    }

    // ── unpublish / republish ────────────────────────────────────────────────

    @Nested
    @DisplayName("unpublish() and republish()")
    class UnpublishRepublish {

        @Test
        @DisplayName("unpublish: PUBLISHED → UNPUBLISHED")
        void unpublish_success() {
            lesson.setWorkflowStatus(LessonWorkflowStatus.PUBLISHED);
            lesson.setPublishedAt(Instant.now());
            given(lessonRepository.findActiveById(lessonId)).willReturn(Optional.of(lesson));
            given(lessonRepository.save(lesson)).willReturn(lesson);
            given(attachmentRepository.countByLesson_IdAndDeletedAtIsNull(lessonId)).willReturn(0L);

            useCase.unpublish(lessonId, adminPrincipal);

            assertThat(lesson.getWorkflowStatus()).isEqualTo(LessonWorkflowStatus.UNPUBLISHED);
            then(eventPublisher).should().publish(
                    eq("LESSON"), eq(lessonId), eq("LessonUnpublishedEvent"), anyString());
        }

        @Test
        @DisplayName("republish: UNPUBLISHED → PUBLISHED")
        void republish_success() {
            lesson.setWorkflowStatus(LessonWorkflowStatus.UNPUBLISHED);
            given(lessonRepository.findActiveById(lessonId)).willReturn(Optional.of(lesson));
            given(lessonRepository.save(lesson)).willReturn(lesson);
            given(attachmentRepository.countByLesson_IdAndDeletedAtIsNull(lessonId)).willReturn(0L);

            useCase.republish(lessonId, adminPrincipal);

            assertThat(lesson.getWorkflowStatus()).isEqualTo(LessonWorkflowStatus.PUBLISHED);
            then(eventPublisher).should().publish(
                    eq("LESSON"), eq(lessonId), eq("LessonPublishedEvent"), anyString());
        }
    }

    // ── autoPublishScheduled ─────────────────────────────────────────────────

    @Test
    @DisplayName("autoPublishScheduled: APPROVED_SCHEDULED → PUBLISHED (no principal required)")
    void autoPublish_success() {
        lesson.setWorkflowStatus(LessonWorkflowStatus.APPROVED_SCHEDULED);
        lesson.setScheduledPublishAt(Instant.now().minusSeconds(60));
        given(lessonRepository.findActiveById(lessonId)).willReturn(Optional.of(lesson));
        given(lessonRepository.save(lesson)).willReturn(lesson);
        given(attachmentRepository.countByLesson_IdAndDeletedAtIsNull(lessonId)).willReturn(0L);

        useCase.autoPublishScheduled(lessonId);

        assertThat(lesson.getWorkflowStatus()).isEqualTo(LessonWorkflowStatus.PUBLISHED);
        assertThat(lesson.getPublishedAt()).isNotNull();
        assertThat(lesson.getScheduledPublishAt()).isNull();
        then(eventPublisher).should().publish(
                eq("LESSON"), eq(lessonId), eq("LessonPublishedEvent"), anyString());
    }

    @Test
    @DisplayName("autoPublishScheduled throws ResourceNotFoundException for missing lesson")
    void autoPublish_notFound() {
        given(lessonRepository.findActiveById(lessonId)).willReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.autoPublishScheduled(lessonId))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
