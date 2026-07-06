package com.xebia.lms.learningdelivery.application.content;

import com.xebia.lms.learningdelivery.application.port.CachePort;
import com.xebia.lms.learningdelivery.application.port.EventPublisherPort;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.domain.shared.AuditAction;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.AuditLogJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseReferenceJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ModuleJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.AuditLogJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.CourseReferenceJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.ModuleJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateModuleRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.ReorderModulesRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.UpdateModuleRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.ModuleResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ConflictException;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.ModuleMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import com.xebia.lms.learningdelivery.util.JsonUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Use case for creating, reading, updating, deleting and reordering modules.
 *
 * <p>Module management is restricted to ADMIN and TRAINER roles.
 * Learners may only read module metadata via the lesson-browsing endpoints.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ManageModuleUseCase {

    private final ModuleJpaRepository moduleRepository;
    private final CourseReferenceJpaRepository courseReferenceRepository;
    private final LessonJpaRepository lessonRepository;
    private final AuditLogJpaRepository auditLogRepository;
    private final ModuleMapper moduleMapper;
    private final CachePort cachePort;
    private final JsonUtil jsonUtil;

    /** Creates a new module appended at the end of the course. */
    @Transactional
    public ModuleResponse create(CreateModuleRequest request, AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        CourseReferenceJpaEntity course = courseReferenceRepository
                .findActiveById(request.courseReferenceId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "CourseReference", request.courseReferenceId()));

        int nextOrder = moduleRepository
                .findMaxDisplayOrderByCourseReferenceId(request.courseReferenceId()) + 1;

        ModuleJpaEntity module = ModuleJpaEntity.builder()
                .courseReference(course)
                .title(request.title())
                .description(request.description())
                .displayOrder(nextOrder)
                .build();

        module = moduleRepository.save(module);
        cachePort.evictContentTree(request.courseReferenceId());

        log.info("Module created: id={} courseRef={} title='{}'",
                 module.getId(), request.courseReferenceId(), request.title());

        return moduleMapper.toResponse(module, 0L);
    }

    /** Retrieves a single module by ID. */
    @Transactional(readOnly = true)
    public ModuleResponse getById(UUID moduleId) {
        ModuleJpaEntity module = findActiveOrThrow(moduleId);
        long count = lessonRepository.countByModule_IdAndDeletedAtIsNull(moduleId);
        return moduleMapper.toResponse(module, count);
    }

    /** Paginated list of active modules for a course reference. */
    @Transactional(readOnly = true)
    public Page<ModuleResponse> listByCourse(UUID courseReferenceId, Pageable pageable) {
        return moduleRepository.findActiveByCourseReferenceId(courseReferenceId, pageable)
                .map(m -> moduleMapper.toResponse(m,
                        lessonRepository.countByModule_IdAndDeletedAtIsNull(m.getId())));
    }

    /** Updates a module's title and description. */
    @Transactional
    public ModuleResponse update(UUID moduleId, UpdateModuleRequest request,
                                 AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        ModuleJpaEntity module = findActiveOrThrow(moduleId);
        module.setTitle(request.title());
        if (request.description() != null) {
            module.setDescription(request.description());
        }

        module = moduleRepository.save(module);
        cachePort.evictModule(moduleId);
        cachePort.evictContentTree(module.getCourseReference().getId());

        log.info("Module updated: id={} by={}", moduleId, principal.userId());
        return moduleMapper.toResponse(module,
                lessonRepository.countByModule_IdAndDeletedAtIsNull(moduleId));
    }

    /** Soft-deletes a module. All child lessons must already be deleted or will cascade. */
    @Transactional
    public void delete(UUID moduleId, AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        ModuleJpaEntity module = findActiveOrThrow(moduleId);
        UUID courseRefId = module.getCourseReference().getId();
        int deletedOrder = module.getDisplayOrder();

        module.softDelete();
        moduleRepository.save(module);

        // Shift subsequent modules down
        moduleRepository.decrementOrderAfterDelete(courseRefId, deletedOrder);

        // Audit
        auditLogRepository.save(AuditLogJpaEntity.builder()
                .entityType(AppConstants.AGGREGATE_MODULE)
                .entityId(moduleId)
                .action(AuditAction.SOFT_DELETED)
                .actorId(principal.userId())
                .metadata(jsonUtil.toJson(Map.of("title", module.getTitle())))
                .occurredAt(Instant.now())
                .build());

        cachePort.evictModule(moduleId);
        cachePort.evictContentTree(courseRefId);

        log.info("Module soft-deleted: id={} by={}", moduleId, principal.userId());
    }

    /**
     * Batch-reorders modules within a course by updating their {@code displayOrder}.
     *
     * <p>All provided module IDs must belong to the same course reference.
     * Gaps in the order sequence are not allowed — the caller must provide
     * a contiguous 0-based ordering for all active modules.
     */
    @Transactional
    public List<ModuleResponse> reorder(UUID courseReferenceId,
                                        ReorderModulesRequest request,
                                        AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        for (ReorderModulesRequest.ModuleOrderItem item : request.items()) {
            ModuleJpaEntity module = findActiveOrThrow(item.moduleId());

            if (!module.getCourseReference().getId().equals(courseReferenceId)) {
                throw new ConflictException(
                        "Module " + item.moduleId() + " does not belong to course " + courseReferenceId);
            }
            module.setDisplayOrder(item.displayOrder());
            moduleRepository.save(module);
        }

        cachePort.evictContentTree(courseReferenceId);
        log.info("Modules reordered: courseRef={} by={}", courseReferenceId, principal.userId());

        return moduleRepository
                .findActiveByCourseReferenceIdOrderByDisplayOrder(courseReferenceId)
                .stream()
                .map(m -> moduleMapper.toResponse(m,
                        lessonRepository.countByModule_IdAndDeletedAtIsNull(m.getId())))
                .toList();
    }

    private ModuleJpaEntity findActiveOrThrow(UUID moduleId) {
        return moduleRepository.findActiveById(moduleId)
                .orElseThrow(() -> new ResourceNotFoundException("Module", moduleId));
    }

    private void requireAdminOrTrainer(AuthenticatedPrincipal principal) {
        if (!principal.isAdminOrTrainer()) {
            throw new ForbiddenException("Only ADMIN or TRAINER may manage modules.");
        }
    }
}
