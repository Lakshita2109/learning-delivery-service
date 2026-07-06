package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link LessonJpaEntity}.
 */
@Repository
public interface LessonJpaRepository extends JpaRepository<LessonJpaEntity, UUID> {

    @Query("SELECT l FROM LessonJpaEntity l WHERE l.id = :id AND l.deletedAt IS NULL")
    Optional<LessonJpaEntity> findActiveById(@Param("id") UUID id);

    /** Admin/Trainer view — all non-deleted lessons in a module. */
    @Query("SELECT l FROM LessonJpaEntity l " +
           "WHERE l.module.id = :moduleId AND l.deletedAt IS NULL " +
           "ORDER BY l.displayOrder ASC")
    Page<LessonJpaEntity> findActiveByModuleId(
            @Param("moduleId") UUID moduleId, Pageable pageable);

    /** Learner view — only PUBLISHED lessons. */
    @Query("SELECT l FROM LessonJpaEntity l " +
           "WHERE l.module.id = :moduleId " +
           "AND l.workflowStatus = :published AND l.deletedAt IS NULL " +
           "ORDER BY l.displayOrder ASC")
    Page<LessonJpaEntity> findPublishedByModuleId(
            @Param("moduleId")  UUID moduleId,
            @Param("published") com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus published,
            Pageable pageable);

    /** Scheduler sweep: lessons due for auto-publish (PublishSchedulerJob). */
    @Query("SELECT l FROM LessonJpaEntity l " +
           "WHERE l.workflowStatus = :approvedScheduled " +
           "AND l.scheduledPublishAt <= :now AND l.deletedAt IS NULL")
    List<LessonJpaEntity> findDueForScheduledPublish(
            @Param("now") Instant now,
            @Param("approvedScheduled")
            com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus approvedScheduled);

    boolean existsByModule_IdAndDisplayOrderAndDeletedAtIsNull(UUID moduleId, Integer displayOrder);

    @Query("SELECT COALESCE(MAX(l.displayOrder), -1) FROM LessonJpaEntity l " +
           "WHERE l.module.id = :moduleId AND l.deletedAt IS NULL")
    int findMaxDisplayOrderByModuleId(@Param("moduleId") UUID moduleId);

    @Modifying
    @Query("UPDATE LessonJpaEntity l SET l.displayOrder = l.displayOrder - 1 " +
           "WHERE l.module.id = :moduleId " +
           "AND l.displayOrder > :deletedOrder AND l.deletedAt IS NULL")
    void decrementOrderAfterDelete(@Param("moduleId") UUID moduleId,
                                   @Param("deletedOrder") int deletedOrder);

    /** Used for module completion roll-up: count of published lessons in a module. */
    @Query("SELECT COUNT(l) FROM LessonJpaEntity l " +
           "WHERE l.module.id = :moduleId " +
           "AND l.workflowStatus = :published AND l.deletedAt IS NULL")
    long countPublishedByModuleId(
            @Param("moduleId")  UUID moduleId,
            @Param("published") com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus published);

    long countByModule_IdAndDeletedAtIsNull(UUID moduleId);
}
