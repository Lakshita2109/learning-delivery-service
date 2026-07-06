package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.WatchProgressJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WatchProgressJpaRepository extends JpaRepository<WatchProgressJpaEntity, UUID> {

    /** Primary upsert key lookup. */
    Optional<WatchProgressJpaEntity> findByLearnerIdAndLesson_Id(UUID learnerId, UUID lessonId);

    List<WatchProgressJpaEntity> findByLearnerId(UUID learnerId);

    @Query("SELECT w FROM WatchProgressJpaEntity w " +
           "WHERE w.learnerId = :learnerId AND w.lesson.module.id = :moduleId")
    List<WatchProgressJpaEntity> findByLearnerIdAndModuleId(
            @Param("learnerId") UUID learnerId, @Param("moduleId") UUID moduleId);

    /**
     * Loads all watch progress records for a learner within one course, with
     * the lesson, module and course-reference associations eagerly initialised
     * via {@code JOIN FETCH} to prevent N+1 queries in the progress summary.
     *
     * <p>Used by {@link com.xebia.lms.learningdelivery.application.progress.ProgressTrackingUseCase#summary}.
     */
    @Query("""
            SELECT w FROM WatchProgressJpaEntity w
            JOIN FETCH w.lesson l
            JOIN FETCH l.module m
            JOIN FETCH m.courseReference cr
            WHERE w.learnerId = :learnerId
              AND cr.id      = :courseReferenceId
            """)
    List<WatchProgressJpaEntity> findByLearnerIdAndCourseReferenceIdEager(
            @Param("learnerId")         UUID learnerId,
            @Param("courseReferenceId") UUID courseReferenceId);

}
