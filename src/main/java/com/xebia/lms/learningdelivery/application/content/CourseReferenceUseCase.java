package com.xebia.lms.learningdelivery.application.content;

import com.xebia.lms.learningdelivery.application.port.CachePort;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseReferenceJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.CourseReferenceJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.ModuleJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateCourseReferenceRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.SyncCourseReferenceRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.CourseReferenceResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ConflictException;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.CourseReferenceMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Use case for managing the course reference cache.
 *
 * <p>Course references are read-only projections of courses owned by the Course Service.
 * This use case is called by:
 * <ul>
 *   <li>Admin sync endpoint (manual reconciliation)</li>
 *   <li>Event consumer when {@code CoursePublishedEvent} / {@code CourseUnpublishedEvent}
 *       arrives on the event bus</li>
 * </ul>
 *
 * <p>This service NEVER creates, updates or deletes the authoritative course data —
 * it only maintains the local cache (SDD BR-G8: each module owns its schema).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CourseReferenceUseCase {

    private final CourseReferenceJpaRepository courseReferenceRepository;
    private final ModuleJpaRepository moduleRepository;
    private final CourseReferenceMapper courseReferenceMapper;
    private final CachePort cachePort;

    /**
     * Registers a new course reference cache entry.
     * Called when a course is first published in the Course Service.
     */
    @Transactional
    public CourseReferenceResponse register(CreateCourseReferenceRequest request,
                                            AuthenticatedPrincipal principal) {
        requireAdmin(principal);

        if (courseReferenceRepository.existsByExternalCourseIdAndDeletedAtIsNull(
                request.externalCourseId())) {
            throw new ConflictException(
                    "Course reference already exists for externalCourseId: "
                    + request.externalCourseId());
        }

        CourseReferenceJpaEntity entity = CourseReferenceJpaEntity.builder()
                .externalCourseId(request.externalCourseId())
                .titleCache(request.titleCache())
                .slugCache(request.slugCache())
                .publishedCache(request.publishedCache())
                .lastSyncedAt(Instant.now())
                .build();

        entity = courseReferenceRepository.save(entity);
        log.info("Course reference registered: id={} externalCourseId={}",
                 entity.getId(), request.externalCourseId());

        return courseReferenceMapper.toResponse(entity, 0L);
    }

    /**
     * Syncs cached metadata for an existing course reference.
     * Called on {@code CoursePublishedEvent} or manual admin reconciliation.
     */
    @Transactional
    public CourseReferenceResponse sync(UUID courseReferenceId,
                                        SyncCourseReferenceRequest request,
                                        AuthenticatedPrincipal principal) {
        requireAdmin(principal);

        CourseReferenceJpaEntity entity = courseReferenceRepository
                .findActiveById(courseReferenceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "CourseReference", courseReferenceId));

        entity.setTitleCache(request.titleCache());
        entity.setSlugCache(request.slugCache());
        entity.setPublishedCache(request.publishedCache());
        entity.setLastSyncedAt(Instant.now());
        entity = courseReferenceRepository.save(entity);

        cachePort.evictContentTree(courseReferenceId);
        log.info("Course reference synced: id={} published={}", courseReferenceId, request.publishedCache());

        long moduleCount = moduleRepository.countByCourseReference_IdAndDeletedAtIsNull(courseReferenceId);
        return courseReferenceMapper.toResponse(entity, moduleCount);
    }

    /** Returns a single course reference by its internal ID. */
    @Transactional(readOnly = true)
    public CourseReferenceResponse getById(UUID courseReferenceId) {
        CourseReferenceJpaEntity entity = courseReferenceRepository
                .findActiveById(courseReferenceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "CourseReference", courseReferenceId));
        long moduleCount = moduleRepository.countByCourseReference_IdAndDeletedAtIsNull(courseReferenceId);
        return courseReferenceMapper.toResponse(entity, moduleCount);
    }

    /** Returns a single course reference by the Course Service's external course ID. */
    @Transactional(readOnly = true)
    public CourseReferenceResponse getByExternalId(UUID externalCourseId) {
        CourseReferenceJpaEntity entity = courseReferenceRepository
                .findByExternalCourseIdAndDeletedAtIsNull(externalCourseId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "CourseReference", externalCourseId));
        long moduleCount = moduleRepository
                .countByCourseReference_IdAndDeletedAtIsNull(entity.getId());
        return courseReferenceMapper.toResponse(entity, moduleCount);
    }

    /** Paginated list of all active course references. */
    @Transactional(readOnly = true)
    public Page<CourseReferenceResponse> list(Pageable pageable) {
        return courseReferenceRepository.findAll(pageable)
                .map(e -> courseReferenceMapper.toResponse(e,
                        moduleRepository.countByCourseReference_IdAndDeletedAtIsNull(e.getId())));
    }

    /**
     * Soft-deletes a course reference (and by cascade, its modules and lessons).
     * Admin only. Used when a course is permanently removed from Course Service.
     */
    @Transactional
    public void delete(UUID courseReferenceId, AuthenticatedPrincipal principal) {
        requireAdmin(principal);

        CourseReferenceJpaEntity entity = courseReferenceRepository
                .findActiveById(courseReferenceId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "CourseReference", courseReferenceId));

        entity.softDelete();
        courseReferenceRepository.save(entity);
        cachePort.evictContentTree(courseReferenceId);

        log.info("Course reference deleted: id={} by={}", courseReferenceId, principal.userId());
    }

    private void requireAdmin(AuthenticatedPrincipal principal) {
        if (!principal.isAdmin()) {
            throw new ForbiddenException("Only ADMIN may manage course references.");
        }
    }
}
