package com.xebia.lms.learningdelivery.unit.progress;

import com.xebia.lms.learningdelivery.application.port.EnrollmentCheckPort;
import com.xebia.lms.learningdelivery.application.port.EventPublisherPort;
import com.xebia.lms.learningdelivery.application.progress.ProgressTrackingUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.*;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.*;
import com.xebia.lms.learningdelivery.interfaces.dto.request.ProgressPingRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.WatchProgressResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.ProgressMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import com.xebia.lms.learningdelivery.util.JsonUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

/**
 * Unit tests for {@link ProgressTrackingUseCase}.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ProgressTrackingUseCase")
class ProgressTrackingUseCaseTest {

    @Mock WatchProgressJpaRepository    watchProgressRepository;
    @Mock LessonCompletionJpaRepository lessonCompletionRepository;
    @Mock ModuleCompletionJpaRepository moduleCompletionRepository;
    @Mock CourseCompletionJpaRepository courseCompletionRepository;
    @Mock LessonJpaRepository           lessonRepository;
    @Mock ModuleJpaRepository           moduleRepository;
    @Mock EnrollmentCheckPort           enrollmentCheckPort;
    @Mock EventPublisherPort            eventPublisher;
    @Mock ProgressMapper                progressMapper;
    @Mock JsonUtil                      jsonUtil;

    @InjectMocks ProgressTrackingUseCase useCase;

    private UUID                  learnerId;
    private UUID                  lessonId;
    private UUID                  moduleId;
    private UUID                  courseRefId;
    private UUID                  externalCourseId;
    private LessonJpaEntity       publishedLesson;
    private WatchProgressJpaEntity existingProgress;
    private AuthenticatedPrincipal learnerPrincipal;
    private AuthenticatedPrincipal adminPrincipal;

    @BeforeEach
    void setUp() {
        learnerId        = UUID.randomUUID();
        lessonId         = UUID.randomUUID();
        moduleId         = UUID.randomUUID();
        courseRefId      = UUID.randomUUID();
        externalCourseId = UUID.randomUUID();

        learnerPrincipal = new AuthenticatedPrincipal(learnerId, "LEARNER", 1);
        adminPrincipal   = new AuthenticatedPrincipal(UUID.randomUUID(), "ADMIN",   1);

        CourseReferenceJpaEntity courseRef = CourseReferenceJpaEntity.builder()
                .id(courseRefId)
                .externalCourseId(externalCourseId)
                .titleCache("Course")
                .slugCache("course")
                .publishedCache(true)
                .lastSyncedAt(Instant.now())
                .build();

        ModuleJpaEntity module = ModuleJpaEntity.builder()
                .id(moduleId)
                .courseReference(courseRef)
                .title("Module")
                .displayOrder(0)
                .build();

        publishedLesson = LessonJpaEntity.builder()
                .id(lessonId)
                .module(module)
                .title("Lesson")
                .lessonType(LessonType.DOCUMENT)
                .displayOrder(0)
                .workflowStatus(LessonWorkflowStatus.PUBLISHED)
                .publishedAt(Instant.now())
                .build();

        existingProgress = WatchProgressJpaEntity.builder()
                .id(UUID.randomUUID())
                .learnerId(learnerId)
                .lesson(publishedLesson)
                .lastPositionSeconds(BigDecimal.ZERO)
                .percentageWatched(BigDecimal.ZERO)
                .updatedAt(Instant.now())
                .build();

        given(jsonUtil.toJson(any())).willReturn("{}");
    }

    // ── ping ─────────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("ping()")
    class Ping {

        @BeforeEach
        void commonStubs() {
            given(lessonRepository.findActiveById(lessonId))
                    .willReturn(Optional.of(publishedLesson));
            given(enrollmentCheckPort.isEnrolled(learnerId, externalCourseId))
                    .willReturn(true);
        }

        @Test
        @DisplayName("upserts watch_progress and returns current state")
        void ping_upsert() {
            ProgressPingRequest req = new ProgressPingRequest(
                    new BigDecimal("60.0"),
                    new BigDecimal("120.0"),
                    new BigDecimal("50.0"));

            given(watchProgressRepository.findByLearnerIdAndLesson_Id(learnerId, lessonId))
                    .willReturn(Optional.of(existingProgress));
            given(watchProgressRepository.save(existingProgress)).willReturn(existingProgress);
            given(lessonCompletionRepository.existsByLearnerIdAndLessonId(learnerId, lessonId))
                    .willReturn(false);
            given(progressMapper.toResponse(existingProgress, false))
                    .willReturn(new WatchProgressResponse(lessonId,
                            new BigDecimal("60.0"), new BigDecimal("120.0"),
                            new BigDecimal("50.0"), false, Instant.now()));

            WatchProgressResponse response = useCase.ping(lessonId, req, learnerPrincipal);

            assertThat(response.percentageWatched())
                    .isEqualByComparingTo(new BigDecimal("50.0"));
            then(watchProgressRepository).should().save(existingProgress);
        }

        @Test
        @DisplayName("creates lesson_completion when threshold is crossed")
        void ping_createsCompletion_whenThresholdCrossed() {
            BigDecimal threshold = new BigDecimal(
                    AppConstants.DEFAULT_COMPLETION_THRESHOLD_PERCENT);
            ProgressPingRequest req = new ProgressPingRequest(
                    new BigDecimal("108.0"),
                    new BigDecimal("120.0"),
                    threshold);

            given(watchProgressRepository.findByLearnerIdAndLesson_Id(learnerId, lessonId))
                    .willReturn(Optional.of(existingProgress));
            given(watchProgressRepository.save(existingProgress)).willReturn(existingProgress);
            given(lessonCompletionRepository.existsByLearnerIdAndLessonId(learnerId, lessonId))
                    .willReturn(false);

            // Roll-up stubs: module not yet complete
            given(lessonRepository.countPublishedByModuleId(moduleId)).willReturn(3L);
            given(lessonCompletionRepository.countCompletedPublishedLessonsInModule(
                    learnerId, moduleId)).willReturn(1L);  // only 1 of 3 done

            given(lessonCompletionRepository.save(any())).willReturn(
                    LessonCompletionJpaEntity.builder()
                            .learnerId(learnerId).lessonId(lessonId).build());
            given(progressMapper.toResponse(existingProgress, true))
                    .willReturn(new WatchProgressResponse(lessonId,
                            new BigDecimal("108.0"), new BigDecimal("120.0"),
                            threshold, true, Instant.now()));

            WatchProgressResponse response = useCase.ping(lessonId, req, learnerPrincipal);

            assertThat(response.completed()).isTrue();
            then(lessonCompletionRepository).should().save(any(LessonCompletionJpaEntity.class));
            then(eventPublisher).should().publish(
                    eq("LESSON"), eq(lessonId), eq("LessonCompletedEvent"), any());
            // Module not complete, so no module roll-up
            then(moduleCompletionRepository).should(never()).save(any());
        }

        @Test
        @DisplayName("cascades to module and course completion when all lessons done")
        void ping_cascadesToCourseCompletion() {
            BigDecimal threshold = new BigDecimal(
                    AppConstants.DEFAULT_COMPLETION_THRESHOLD_PERCENT);
            ProgressPingRequest req = new ProgressPingRequest(
                    new BigDecimal("108.0"), new BigDecimal("120.0"), threshold);

            given(watchProgressRepository.findByLearnerIdAndLesson_Id(learnerId, lessonId))
                    .willReturn(Optional.of(existingProgress));
            given(watchProgressRepository.save(existingProgress)).willReturn(existingProgress);
            given(lessonCompletionRepository.existsByLearnerIdAndLessonId(learnerId, lessonId))
                    .willReturn(false);
            given(lessonCompletionRepository.save(any())).willReturn(
                    LessonCompletionJpaEntity.builder()
                            .learnerId(learnerId).lessonId(lessonId).build());

            // All published lessons in module now complete
            given(lessonRepository.countPublishedByModuleId(moduleId)).willReturn(2L);
            given(lessonCompletionRepository.countCompletedPublishedLessonsInModule(
                    learnerId, moduleId)).willReturn(2L);
            given(moduleCompletionRepository.existsByLearnerIdAndModuleId(learnerId, moduleId))
                    .willReturn(false);
            given(moduleCompletionRepository.save(any())).willReturn(
                    ModuleCompletionJpaEntity.builder()
                            .learnerId(learnerId).moduleId(moduleId).build());

            // All modules in course now complete
            given(moduleRepository.countByCourseReference_IdAndDeletedAtIsNull(courseRefId))
                    .willReturn(1L);
            given(moduleCompletionRepository.countCompletedModulesInCourse(learnerId, courseRefId))
                    .willReturn(1L);
            given(courseCompletionRepository.existsByLearnerIdAndCourseReferenceId(
                    learnerId, courseRefId)).willReturn(false);
            given(courseCompletionRepository.save(any())).willReturn(
                    CourseCompletionJpaEntity.builder()
                            .learnerId(learnerId).courseReferenceId(courseRefId).build());

            given(progressMapper.toResponse(existingProgress, true))
                    .willReturn(new WatchProgressResponse(lessonId, BigDecimal.ZERO,
                            BigDecimal.ZERO, threshold, true, Instant.now()));

            useCase.ping(lessonId, req, learnerPrincipal);

            then(moduleCompletionRepository).should().save(any(ModuleCompletionJpaEntity.class));
            then(courseCompletionRepository).should().save(any(CourseCompletionJpaEntity.class));
            then(eventPublisher).should().publish(
                    eq("MODULE"), eq(moduleId), eq("ModuleCompletedEvent"), any());
            then(eventPublisher).should().publish(
                    eq("COURSE"), eq(courseRefId), eq("CourseCompletedEvent"), any());
        }

        @Test
        @DisplayName("throws ForbiddenException when learner is not enrolled")
        void ping_notEnrolled() {
            ProgressPingRequest req = new ProgressPingRequest(
                    BigDecimal.TEN, null, BigDecimal.TEN);
            given(enrollmentCheckPort.isEnrolled(learnerId, externalCourseId))
                    .willReturn(false);

            assertThatThrownBy(() -> useCase.ping(lessonId, req, learnerPrincipal))
                    .isInstanceOf(ForbiddenException.class)
                    .hasMessageContaining("enrolled");
        }

        @Test
        @DisplayName("throws ForbiddenException when called by non-LEARNER role")
        void ping_forbiddenForAdmin() {
            ProgressPingRequest req = new ProgressPingRequest(
                    BigDecimal.TEN, null, BigDecimal.TEN);

            assertThatThrownBy(() -> useCase.ping(lessonId, req, adminPrincipal))
                    .isInstanceOf(ForbiddenException.class);
            then(lessonRepository).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("throws ResourceNotFoundException for unpublished lesson")
        void ping_lessonNotPublished() {
            publishedLesson.setWorkflowStatus(LessonWorkflowStatus.DRAFT);
            ProgressPingRequest req = new ProgressPingRequest(
                    BigDecimal.TEN, null, BigDecimal.TEN);

            assertThatThrownBy(() -> useCase.ping(lessonId, req, learnerPrincipal))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("does not create duplicate lesson_completion on repeated pings above threshold")
        void ping_noduplicateCompletion() {
            BigDecimal threshold = new BigDecimal(
                    AppConstants.DEFAULT_COMPLETION_THRESHOLD_PERCENT);
            ProgressPingRequest req = new ProgressPingRequest(
                    new BigDecimal("108.0"), new BigDecimal("120.0"), threshold);

            given(watchProgressRepository.findByLearnerIdAndLesson_Id(learnerId, lessonId))
                    .willReturn(Optional.of(existingProgress));
            given(watchProgressRepository.save(existingProgress)).willReturn(existingProgress);
            // Already completed
            given(lessonCompletionRepository.existsByLearnerIdAndLessonId(learnerId, lessonId))
                    .willReturn(true);
            given(progressMapper.toResponse(existingProgress, true))
                    .willReturn(new WatchProgressResponse(lessonId, BigDecimal.ZERO,
                            BigDecimal.ZERO, threshold, true, Instant.now()));

            useCase.ping(lessonId, req, learnerPrincipal);

            then(lessonCompletionRepository).should(never()).save(any());
            then(eventPublisher).shouldHaveNoInteractions();
        }
    }
}
