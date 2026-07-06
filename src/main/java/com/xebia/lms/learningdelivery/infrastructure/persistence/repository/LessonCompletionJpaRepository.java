package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonCompletionJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link LessonCompletionJpaEntity}.
 *
 * <p>The module-roll-up query uses a native SQL JOIN because
 * {@code LessonCompletionJpaEntity.lessonId} is a plain {@code UUID} column
 * (no mapped {@code @ManyToOne} relationship), so JPQL cross-entity joins are
 * not available on that field.
 */
@Repository
public interface LessonCompletionJpaRepository
        extends JpaRepository<LessonCompletionJpaEntity, UUID> {

    Optional<LessonCompletionJpaEntity> findByLearnerIdAndLessonId(UUID learnerId, UUID lessonId);

    boolean existsByLearnerIdAndLessonId(UUID learnerId, UUID lessonId);

    List<LessonCompletionJpaEntity> findByLearnerId(UUID learnerId);

    /**
     * Count of completed PUBLISHED lessons within a module for a learner.
     * Used by the progress tracking roll-up to determine whether to award a
     * {@code module_completion} record.
     *
     * <p>Native query required because {@code lesson_completion.lesson_id} is a
     * plain UUID column, not a JPA-mapped relationship.
     */
    @Query(value = """
            SELECT COUNT(*)
            FROM   lesson_completion lc
            JOIN   lesson l ON l.id = lc.lesson_id
            WHERE  lc.learner_id     = :learnerId
            AND    l.module_id       = :moduleId
            AND    l.workflow_status = 'PUBLISHED'
            AND    l.deleted_at      IS NULL
            """,
            nativeQuery = true)
    long countCompletedPublishedLessonsInModule(
            @Param("learnerId") UUID learnerId,
            @Param("moduleId")  UUID moduleId);

    /**
     * Returns all completed lesson IDs for a learner within a course in a
     * single native SQL query, eliminating the N+1 that would arise from
     * calling {@code existsByLearnerIdAndLessonId} inside a stream.
     *
     * <p>Used by {@link com.xebia.lms.learningdelivery.application.progress.ProgressTrackingUseCase#summary}
     * to batch-check completion in O(1) per lesson after one DB round-trip.
     */
    @Query(value = """
            SELECT lc.lesson_id
            FROM   lesson_completion lc
            JOIN   lesson l  ON l.id  = lc.lesson_id
            JOIN   module m  ON m.id  = l.module_id
            WHERE  lc.learner_id          = :learnerId
              AND  m.course_reference_id  = :courseReferenceId
            """,
            nativeQuery = true)
    List<String> findCompletedLessonIdsByCourseAndLearner(
            @Param("learnerId")         UUID learnerId,
            @Param("courseReferenceId") UUID courseReferenceId);

}
