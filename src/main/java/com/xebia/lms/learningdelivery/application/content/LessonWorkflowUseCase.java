package com.xebia.lms.learningdelivery.application.content;

import com.xebia.lms.learningdelivery.application.port.CachePort;
import com.xebia.lms.learningdelivery.application.port.EventPublisherPort;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStateMachine;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.domain.shared.AuditAction;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.AuditLogJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.AttachmentJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.AuditLogJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.LessonWorkflowRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.LessonResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.LessonMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import com.xebia.lms.learningdelivery.util.JsonUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Use case for lesson workflow transitions.
 *
 * <p>All transitions are validated by {@link LessonWorkflowStateMachine}
 * and audited in the {@code audit_log} table. Domain events are written
 * to the outbox table in the same transaction (Transactional Outbox pattern).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LessonWorkflowUseCase {

    private final LessonJpaRepository lessonRepository;
    private final AttachmentJpaRepository attachmentRepository;
    private final AuditLogJpaRepository auditLogRepository;
    private final LessonWorkflowStateMachine stateMachine;
    private final LessonMapper lessonMapper;
    private final EventPublisherPort eventPublisher;
    private final CachePort cachePort;
    private final JsonUtil jsonUtil;

    /** Submits a DRAFT lesson for review (DRAFT → IN_REVIEW). */
    @Transactional
    public LessonResponse submitForReview(UUID lessonId, AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);
        LessonJpaEntity lesson = findActiveOrThrow(lessonId);

        stateMachine.transition(lesson.getWorkflowStatus(), LessonWorkflowStatus.IN_REVIEW);
        lesson.setWorkflowStatus(LessonWorkflowStatus.IN_REVIEW);
        lesson.setReviewerComment(null);
        lesson = lessonRepository.save(lesson);

        audit(lesson, AuditAction.SUBMITTED_FOR_REVIEW, principal.userId(), null);
        evictCaches(lesson);

        log.info("Lesson submitted for review: id={} by={}", lessonId, principal.userId());
        return mapWithCount(lesson);
    }

    /**
     * Approves a lesson in review.
     * <ul>
     *   <li>If {@code request.scheduledPublishAt()} is non-null and in the future →
     *       {@code APPROVED_SCHEDULED}</li>
     *   <li>Otherwise → immediately {@code PUBLISHED}</li>
     * </ul>
     */
    @Transactional
    public LessonResponse approve(UUID lessonId, LessonWorkflowRequest request,
                                  AuthenticatedPrincipal principal) {
        requireAdmin(principal);
        LessonJpaEntity lesson = findActiveOrThrow(lessonId);

        boolean hasSchedule = request.scheduledPublishAt() != null
                && request.scheduledPublishAt().isAfter(Instant.now());

        LessonWorkflowStatus targetStatus = hasSchedule
                ? LessonWorkflowStatus.APPROVED_SCHEDULED
                : LessonWorkflowStatus.PUBLISHED;

        stateMachine.transition(lesson.getWorkflowStatus(), targetStatus);
        lesson.setWorkflowStatus(targetStatus);
        lesson.setReviewerComment(request.reviewerComment());

        if (!hasSchedule) {
            lesson.setPublishedAt(Instant.now());
            lesson.setScheduledPublishAt(null);
        } else {
            lesson.setScheduledPublishAt(request.scheduledPublishAt());
        }

        lesson = lessonRepository.save(lesson);

        AuditAction action = hasSchedule ? AuditAction.APPROVED : AuditAction.PUBLISHED;
        audit(lesson, action, principal.userId(),
              Map.of("targetStatus", targetStatus.name()));

        if (!hasSchedule) {
            publishLessonPublishedEvent(lesson);
        }

        evictCaches(lesson);
        log.info("Lesson approved: id={} status={} by={}", lessonId, targetStatus, principal.userId());
        return mapWithCount(lesson);
    }

    /** Rejects a lesson in review (IN_REVIEW → REJECTED). */
    @Transactional
    public LessonResponse reject(UUID lessonId, LessonWorkflowRequest request,
                                 AuthenticatedPrincipal principal) {
        requireAdmin(principal);
        LessonJpaEntity lesson = findActiveOrThrow(lessonId);

        stateMachine.transition(lesson.getWorkflowStatus(), LessonWorkflowStatus.REJECTED);
        lesson.setWorkflowStatus(LessonWorkflowStatus.REJECTED);
        lesson.setReviewerComment(request.reviewerComment());
        lesson = lessonRepository.save(lesson);

        audit(lesson, AuditAction.REJECTED, principal.userId(),
              Map.of("comment", request.reviewerComment() != null ? request.reviewerComment() : ""));

        evictCaches(lesson);
        log.info("Lesson rejected: id={} by={}", lessonId, principal.userId());
        return mapWithCount(lesson);
    }

    /** Re-submits a REJECTED lesson for review (REJECTED → IN_REVIEW). */
    @Transactional
    public LessonResponse resubmit(UUID lessonId, AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);
        LessonJpaEntity lesson = findActiveOrThrow(lessonId);

        stateMachine.transition(lesson.getWorkflowStatus(), LessonWorkflowStatus.IN_REVIEW);
        lesson.setWorkflowStatus(LessonWorkflowStatus.IN_REVIEW);
        lesson.setReviewerComment(null);
        lesson = lessonRepository.save(lesson);

        audit(lesson, AuditAction.SUBMITTED_FOR_REVIEW, principal.userId(),
              Map.of("previousStatus", "REJECTED"));
        evictCaches(lesson);

        return mapWithCount(lesson);
    }

    /** Unpublishes a PUBLISHED lesson (PUBLISHED → UNPUBLISHED). */
    @Transactional
    public LessonResponse unpublish(UUID lessonId, AuthenticatedPrincipal principal) {
        requireAdmin(principal);
        LessonJpaEntity lesson = findActiveOrThrow(lessonId);

        stateMachine.transition(lesson.getWorkflowStatus(), LessonWorkflowStatus.UNPUBLISHED);
        lesson.setWorkflowStatus(LessonWorkflowStatus.UNPUBLISHED);
        lesson = lessonRepository.save(lesson);

        audit(lesson, AuditAction.UNPUBLISHED, principal.userId(), null);
        publishLessonUnpublishedEvent(lesson);
        evictCaches(lesson);

        log.info("Lesson unpublished: id={} by={}", lessonId, principal.userId());
        return mapWithCount(lesson);
    }

    /** Republishes an UNPUBLISHED lesson (UNPUBLISHED → PUBLISHED). */
    @Transactional
    public LessonResponse republish(UUID lessonId, AuthenticatedPrincipal principal) {
        requireAdmin(principal);
        LessonJpaEntity lesson = findActiveOrThrow(lessonId);

        stateMachine.transition(lesson.getWorkflowStatus(), LessonWorkflowStatus.PUBLISHED);
        lesson.setWorkflowStatus(LessonWorkflowStatus.PUBLISHED);
        if (lesson.getPublishedAt() == null) lesson.setPublishedAt(Instant.now());
        lesson = lessonRepository.save(lesson);

        audit(lesson, AuditAction.PUBLISHED, principal.userId(),
              Map.of("republish", true));
        publishLessonPublishedEvent(lesson);
        evictCaches(lesson);

        log.info("Lesson republished: id={} by={}", lessonId, principal.userId());
        return mapWithCount(lesson);
    }

    /**
     * Called by {@link com.xebia.lms.learningdelivery.infrastructure.scheduler.PublishSchedulerJob}
     * for APPROVED_SCHEDULED lessons whose time has arrived.
     * No principal required — system actor.
     */
    @Transactional
    public void autoPublishScheduled(UUID lessonId) {
        LessonJpaEntity lesson = findActiveOrThrow(lessonId);

        stateMachine.transition(lesson.getWorkflowStatus(), LessonWorkflowStatus.PUBLISHED);
        lesson.setWorkflowStatus(LessonWorkflowStatus.PUBLISHED);
        lesson.setPublishedAt(Instant.now());
        lesson.setScheduledPublishAt(null);
        lesson = lessonRepository.save(lesson);

        audit(lesson, AuditAction.PUBLISHED, new UUID(0, 0), Map.of("trigger", "scheduler"));
        publishLessonPublishedEvent(lesson);
        evictCaches(lesson);
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private LessonJpaEntity findActiveOrThrow(UUID lessonId) {
        return lessonRepository.findActiveById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson", lessonId));
    }

    private LessonResponse mapWithCount(LessonJpaEntity lesson) {
        long count = attachmentRepository.countByLesson_IdAndDeletedAtIsNull(lesson.getId());
        return lessonMapper.toResponse(lesson, count);
    }

    private void audit(LessonJpaEntity lesson, AuditAction action, UUID actorId,
                       Map<String, Object> extra) {
        auditLogRepository.save(AuditLogJpaEntity.builder()
                .entityType(AppConstants.AGGREGATE_LESSON)
                .entityId(lesson.getId())
                .action(action)
                .actorId(actorId)
                .metadata(extra != null ? jsonUtil.toJson(extra) : null)
                .occurredAt(Instant.now())
                .build());
    }

    private void publishLessonPublishedEvent(LessonJpaEntity lesson) {
        String payload = jsonUtil.toJson(Map.of(
                "lessonId", lesson.getId().toString(),
                "moduleId", lesson.getModule().getId().toString(),
                "courseReferenceId", lesson.getModule().getCourseReference().getId().toString(),
                "title", lesson.getTitle(),
                "publishedAt", lesson.getPublishedAt().toString()
        ));
        eventPublisher.publish(AppConstants.AGGREGATE_LESSON, lesson.getId(),
                               AppConstants.EVENT_LESSON_PUBLISHED, payload);
    }

    private void publishLessonUnpublishedEvent(LessonJpaEntity lesson) {
        String payload = jsonUtil.toJson(Map.of(
                "lessonId", lesson.getId().toString(),
                "moduleId", lesson.getModule().getId().toString(),
                "courseReferenceId", lesson.getModule().getCourseReference().getId().toString()
        ));
        eventPublisher.publish(AppConstants.AGGREGATE_LESSON, lesson.getId(),
                               AppConstants.EVENT_LESSON_UNPUBLISHED, payload);
    }

    private void evictCaches(LessonJpaEntity lesson) {
        cachePort.evictLesson(lesson.getId());
        cachePort.evictContentTree(lesson.getModule().getCourseReference().getId());
    }

    private void requireAdmin(AuthenticatedPrincipal principal) {
        if (!principal.isAdmin()) {
            throw new ForbiddenException("Only ADMIN may approve, reject or unpublish lessons.");
        }
    }

    private void requireAdminOrTrainer(AuthenticatedPrincipal principal) {
        if (!principal.isAdminOrTrainer()) {
            throw new ForbiddenException("Only ADMIN or TRAINER may perform this workflow action.");
        }
    }
}
