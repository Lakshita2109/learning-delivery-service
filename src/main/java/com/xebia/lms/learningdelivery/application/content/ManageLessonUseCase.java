package com.xebia.lms.learningdelivery.application.content;

import com.xebia.lms.learningdelivery.application.port.CachePort;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ModuleJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.AttachmentJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.ModuleJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateLessonRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.ReorderLessonsRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.UpdateLessonRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.LessonResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ConflictException;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.LessonMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Use case for CRUD and reorder operations on lessons.
 *
 * <p>Separates structural management (create/update/delete/reorder) from
 * workflow management ({@link LessonWorkflowUseCase}).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ManageLessonUseCase {

    private final LessonJpaRepository lessonRepository;
    private final ModuleJpaRepository moduleRepository;
    private final AttachmentJpaRepository attachmentRepository;
    private final LessonMapper lessonMapper;
    private final CachePort cachePort;

    @Transactional
    public LessonResponse create(CreateLessonRequest request, AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        ModuleJpaEntity module = moduleRepository.findActiveById(request.moduleId())
                .orElseThrow(() -> new ResourceNotFoundException("Module", request.moduleId()));

        int nextOrder = lessonRepository.findMaxDisplayOrderByModuleId(request.moduleId()) + 1;

        LessonJpaEntity lesson = LessonJpaEntity.builder()
                .module(module)
                .title(request.title())
                .description(request.description())
                .lessonType(request.lessonType())
                .displayOrder(nextOrder)
                .videoId(request.videoId())
                .scheduledPublishAt(request.scheduledPublishAt())
                .build();

        lesson = lessonRepository.save(lesson);
        cachePort.evictContentTree(module.getCourseReference().getId());

        log.info("Lesson created: id={} moduleId={} title='{}'",
                 lesson.getId(), request.moduleId(), request.title());

        return lessonMapper.toResponse(lesson, 0L);
    }

    /** Returns a single lesson. Learners only see PUBLISHED lessons. */
    @Transactional(readOnly = true)
    public LessonResponse getById(UUID lessonId, AuthenticatedPrincipal principal) {
        LessonJpaEntity lesson = lessonRepository.findActiveById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson", lessonId));

        if (principal.isLearner() && !lesson.isPublished()) {
            throw new ResourceNotFoundException("Lesson", lessonId);
        }

        long attachmentCount = attachmentRepository.countByLesson_IdAndDeletedAtIsNull(lessonId);
        return lessonMapper.toResponse(lesson, attachmentCount);
    }

    /** Admin/Trainer: all lessons in module. Learner: published lessons only. */
    @Transactional(readOnly = true)
    public Page<LessonResponse> listByModule(UUID moduleId, AuthenticatedPrincipal principal,
                                             Pageable pageable) {
        Page<LessonJpaEntity> lessons = principal.isLearner()
                ? lessonRepository.findPublishedByModuleId(moduleId, com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus.PUBLISHED, pageable)
                : lessonRepository.findActiveByModuleId(moduleId, pageable);

        return lessons.map(l -> lessonMapper.toResponse(l,
                attachmentRepository.countByLesson_IdAndDeletedAtIsNull(l.getId())));
    }

    @Transactional
    public LessonResponse update(UUID lessonId, UpdateLessonRequest request,
                                 AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        LessonJpaEntity lesson = findActiveOrThrow(lessonId);
        lesson.setTitle(request.title());
        lesson.setDescription(request.description());
        lesson.setLessonType(request.lessonType());
        lesson.setVideoId(request.videoId());
        lesson.setScheduledPublishAt(request.scheduledPublishAt());

        lesson = lessonRepository.save(lesson);
        cachePort.evictLesson(lessonId);
        cachePort.evictContentTree(lesson.getModule().getCourseReference().getId());

        log.info("Lesson updated: id={} by={}", lessonId, principal.userId());
        return lessonMapper.toResponse(lesson,
                attachmentRepository.countByLesson_IdAndDeletedAtIsNull(lessonId));
    }

    @Transactional
    public void delete(UUID lessonId, AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        LessonJpaEntity lesson = findActiveOrThrow(lessonId);
        int deletedOrder = lesson.getDisplayOrder();
        UUID moduleId = lesson.getModule().getId();

        lesson.softDelete();
        lessonRepository.save(lesson);
        lessonRepository.decrementOrderAfterDelete(moduleId, deletedOrder);

        cachePort.evictLesson(lessonId);
        cachePort.evictContentTree(lesson.getModule().getCourseReference().getId());

        log.info("Lesson soft-deleted: id={} by={}", lessonId, principal.userId());
    }

    @Transactional
    public List<LessonResponse> reorder(UUID moduleId, ReorderLessonsRequest request,
                                        AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        for (ReorderLessonsRequest.LessonOrderItem item : request.items()) {
            LessonJpaEntity lesson = findActiveOrThrow(item.lessonId());
            if (!lesson.getModule().getId().equals(moduleId)) {
                throw new ConflictException(
                        "Lesson " + item.lessonId() + " does not belong to module " + moduleId);
            }
            lesson.setDisplayOrder(item.displayOrder());
            lessonRepository.save(lesson);
        }

        ModuleJpaEntity module = moduleRepository.findActiveById(moduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Module", moduleId));
        cachePort.evictContentTree(module.getCourseReference().getId());

        return lessonRepository.findActiveByModuleId(moduleId, Pageable.unpaged())
                .map(l -> lessonMapper.toResponse(l,
                        attachmentRepository.countByLesson_IdAndDeletedAtIsNull(l.getId())))
                .toList();
    }

    LessonJpaEntity findActiveOrThrow(UUID lessonId) {
        return lessonRepository.findActiveById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson", lessonId));
    }

    private void requireAdminOrTrainer(AuthenticatedPrincipal principal) {
        if (!principal.isAdminOrTrainer()) {
            throw new ForbiddenException("Only ADMIN or TRAINER may manage lesson content.");
        }
    }
}
