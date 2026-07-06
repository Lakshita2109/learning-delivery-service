package com.xebia.lms.learningdelivery.application.progress;

import com.xebia.lms.learningdelivery.application.port.EnrollmentCheckPort;
import org.springframework.data.domain.Pageable;
import com.xebia.lms.learningdelivery.application.port.EventPublisherPort;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.*;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.*;
import com.xebia.lms.learningdelivery.interfaces.dto.request.ProgressPingRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.ProgressSummaryResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.response.WatchProgressResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.ProgressMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import com.xebia.lms.learningdelivery.util.JsonUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.stream.Collectors;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.UUID;

/**
 * Use case for learner progress tracking.
 *
 * <p>Progress tracking covers:
 * <ul>
 *   <li><strong>Progress ping</strong> — upsert of {@code watch_progress} on every client ping</li>
 *   <li><strong>Completion detection</strong> — creates {@code lesson_completion} when
 *       {@code percentageWatched} crosses the threshold</li>
 *   <li><strong>Roll-up</strong> — computes module and course completions after each lesson completes</li>
 *   <li><strong>Event publishing</strong> — emits completion events via the outbox</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ProgressTrackingUseCase {

    private final WatchProgressJpaRepository watchProgressRepository;
    private final LessonCompletionJpaRepository lessonCompletionRepository;
    private final ModuleCompletionJpaRepository moduleCompletionRepository;
    private final CourseCompletionJpaRepository courseCompletionRepository;
    private final LessonJpaRepository lessonRepository;
    private final ModuleJpaRepository moduleRepository;
    private final EnrollmentCheckPort enrollmentCheckPort;
    private final EventPublisherPort eventPublisher;
    private final ProgressMapper progressMapper;
    private final JsonUtil jsonUtil;

    /**
     * Upserts progress for a learner on a lesson.
     *
     * <p>Checks enrollment before accepting progress. Creates a
     * {@code lesson_completion} row when the threshold is crossed for the
     * first time, then triggers the module and course roll-up.
     */
    @Transactional
    public WatchProgressResponse ping(UUID lessonId, ProgressPingRequest request,
                                      AuthenticatedPrincipal principal) {
        requireLearner(principal);

        LessonJpaEntity lesson = lessonRepository.findActiveById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson", lessonId));

        if (!lesson.isPublished()) {
            throw new ResourceNotFoundException("Lesson", lessonId);
        }

        UUID courseRefId = lesson.getModule().getCourseReference().getExternalCourseId();
        checkEnrollment(principal.userId(), courseRefId);

        // Upsert watch_progress
        WatchProgressJpaEntity progress = watchProgressRepository
                .findByLearnerIdAndLesson_Id(principal.userId(), lessonId)
                .orElseGet(() -> WatchProgressJpaEntity.builder()
                        .learnerId(principal.userId())
                        .lesson(lesson)
                        .build());

        progress.setLastPositionSeconds(request.lastPositionSeconds());
        progress.setPercentageWatched(request.percentageWatched());
        if (request.durationSeconds() != null) {
            progress.setDurationSeconds(request.durationSeconds());
        }
        progress.setUpdatedAt(Instant.now());
        progress = watchProgressRepository.save(progress);

        // Completion check
        boolean completed = lessonCompletionRepository
                .existsByLearnerIdAndLessonId(principal.userId(), lessonId);

        boolean crossedThreshold = request.percentageWatched()
                .intValue() >= AppConstants.DEFAULT_COMPLETION_THRESHOLD_PERCENT;

        if (crossedThreshold && !completed) {
            completeLessonAndRollUp(principal.userId(), lesson);
            completed = true;
        }

        return progressMapper.toResponse(progress, completed);
    }

    /**
     * Returns all lesson progress for a learner within a course.
     *
     * <p><strong>N+1 prevention</strong>: uses two queries only regardless of
     * lesson count:
     * <ol>
     *   <li>Single JOIN FETCH query for watch-progress rows (with lesson/module/courseRef eager)</li>
     *   <li>Single batch query for all completed lesson IDs in the course</li>
     * </ol>
     */
    @Transactional(readOnly = true)
    public ProgressSummaryResponse summary(UUID courseReferenceId,
                                           AuthenticatedPrincipal principal) {
        requireLearner(principal);

        // Query 1: all watch-progress rows for this learner in this course (JOIN FETCH)
        List<WatchProgressJpaEntity> progresses =
                watchProgressRepository.findByLearnerIdAndCourseReferenceIdEager(
                        principal.userId(), courseReferenceId);

        // Query 2: all completed lesson IDs in this course for this learner (batch).
        // Native query returns UUIDs as String via PostgreSQL JDBC projection; parse here.
        Set<UUID> completedLessonIds = lessonCompletionRepository
                .findCompletedLessonIdsByCourseAndLearner(principal.userId(), courseReferenceId)
                .stream()
                .map(UUID::fromString)
                .collect(java.util.stream.Collectors.toSet());

        List<WatchProgressResponse> lessonProgresses = progresses.stream()
                .map(p -> progressMapper.toResponse(
                        p,
                        completedLessonIds.contains(p.getLesson().getId())))  // O(1) lookup
                .toList();

        long totalModules = moduleRepository.countByCourseReference_IdAndDeletedAtIsNull(courseReferenceId);
        long completedModules = moduleCompletionRepository.countCompletedModulesInCourse(
                principal.userId(), courseReferenceId);

        CourseCompletionJpaEntity courseCompletion = courseCompletionRepository
                .findByLearnerIdAndCourseReferenceId(principal.userId(), courseReferenceId)
                .orElse(null);

        com.xebia.lms.learningdelivery.domain.progress.ProgressStatus status =
                courseCompletion != null
                ? com.xebia.lms.learningdelivery.domain.progress.ProgressStatus.COMPLETED
                : com.xebia.lms.learningdelivery.domain.progress.ProgressStatus.IN_PROGRESS;

        return new ProgressSummaryResponse(
                principal.userId(), courseReferenceId, status,
                completedModules, totalModules,
                courseCompletion != null ? courseCompletion.getCompletedAt() : null,
                lessonProgresses);
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private void completeLessonAndRollUp(UUID learnerId, LessonJpaEntity lesson) {
        // Create lesson_completion
        lessonCompletionRepository.save(LessonCompletionJpaEntity.builder()
                .learnerId(learnerId)
                .lessonId(lesson.getId())
                .completedAt(Instant.now())
                .build());

        String lessonPayload = jsonUtil.toJson(Map.of(
                "learnerId", learnerId.toString(),
                "lessonId", lesson.getId().toString(),
                "moduleId", lesson.getModule().getId().toString()));
        eventPublisher.publish(AppConstants.AGGREGATE_LESSON, lesson.getId(),
                               AppConstants.EVENT_LESSON_COMPLETED, lessonPayload);

        log.info("Lesson completed: learnerId={} lessonId={}", learnerId, lesson.getId());

        // Module roll-up
        UUID moduleId = lesson.getModule().getId();
        long publishedInModule = lessonRepository.countPublishedByModuleId(moduleId, com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus.PUBLISHED);
        long completedInModule = lessonCompletionRepository
                .countCompletedPublishedLessonsInModule(learnerId, moduleId);

        if (publishedInModule > 0 && completedInModule >= publishedInModule) {
            boolean alreadyDone = moduleCompletionRepository
                    .existsByLearnerIdAndModuleId(learnerId, moduleId);
            if (!alreadyDone) {
                moduleCompletionRepository.save(ModuleCompletionJpaEntity.builder()
                        .learnerId(learnerId)
                        .moduleId(moduleId)
                        .completedAt(Instant.now())
                        .build());

                String modulePayload = jsonUtil.toJson(Map.of(
                        "learnerId", learnerId.toString(),
                        "moduleId", moduleId.toString()));
                eventPublisher.publish(AppConstants.AGGREGATE_MODULE, moduleId,
                                       AppConstants.EVENT_MODULE_COMPLETED, modulePayload);

                log.info("Module completed: learnerId={} moduleId={}", learnerId, moduleId);

                // Course roll-up
                UUID courseRefId = lesson.getModule().getCourseReference().getId();
                long totalModules = moduleRepository.countByCourseReference_IdAndDeletedAtIsNull(courseRefId);
                long completedModules = moduleCompletionRepository
                        .countCompletedModulesInCourse(learnerId, courseRefId);

                if (totalModules > 0 && completedModules >= totalModules) {
                    boolean courseDone = courseCompletionRepository
                            .existsByLearnerIdAndCourseReferenceId(learnerId, courseRefId);
                    if (!courseDone) {
                        courseCompletionRepository.save(CourseCompletionJpaEntity.builder()
                                .learnerId(learnerId)
                                .courseReferenceId(courseRefId)
                                .completedAt(Instant.now())
                                .build());

                        String coursePayload = jsonUtil.toJson(Map.of(
                                "learnerId", learnerId.toString(),
                                "courseReferenceId", courseRefId.toString()));
                        eventPublisher.publish(AppConstants.AGGREGATE_COURSE, courseRefId,
                                               AppConstants.EVENT_COURSE_COMPLETED, coursePayload);

                        log.info("Course completed: learnerId={} courseRefId={}", learnerId, courseRefId);
                    }
                }
            }
        }
    }

    private void checkEnrollment(UUID learnerId, UUID externalCourseId) {
        if (!enrollmentCheckPort.isEnrolled(learnerId, externalCourseId)) {
            throw new ForbiddenException(
                    "Learner is not enrolled in this course and cannot track progress.");
        }
    }

    private void requireLearner(AuthenticatedPrincipal principal) {
        if (!principal.isLearner()) {
            throw new ForbiddenException("Only LEARNER may submit progress pings.");
        }
    }
}
