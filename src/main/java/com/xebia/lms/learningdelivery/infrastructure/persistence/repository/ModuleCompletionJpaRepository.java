package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ModuleCompletionJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link ModuleCompletionJpaEntity}.
 *
 * <p>The course-roll-up query uses a native SQL JOIN because
 * {@code ModuleCompletionJpaEntity.moduleId} is a plain {@code UUID} column
 * (no mapped {@code @ManyToOne} relationship).
 */
@Repository
public interface ModuleCompletionJpaRepository
        extends JpaRepository<ModuleCompletionJpaEntity, UUID> {

    Optional<ModuleCompletionJpaEntity> findByLearnerIdAndModuleId(UUID learnerId, UUID moduleId);

    boolean existsByLearnerIdAndModuleId(UUID learnerId, UUID moduleId);

    List<ModuleCompletionJpaEntity> findByLearnerId(UUID learnerId);

    /**
     * Count of completed non-deleted modules in a course for a learner.
     * Used by the progress tracking roll-up to determine whether to award a
     * {@code course_completion} record.
     */
    @Query(value = """
            SELECT COUNT(*)
            FROM   module_completion mc
            JOIN   module m ON m.id = mc.module_id
            WHERE  mc.learner_id          = :learnerId
            AND    m.course_reference_id  = :courseReferenceId
            AND    m.deleted_at           IS NULL
            """,
            nativeQuery = true)
    long countCompletedModulesInCourse(
            @Param("learnerId")         UUID learnerId,
            @Param("courseReferenceId") UUID courseReferenceId);
}
