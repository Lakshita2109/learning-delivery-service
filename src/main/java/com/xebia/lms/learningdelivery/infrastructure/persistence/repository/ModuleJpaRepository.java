package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ModuleJpaEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link ModuleJpaEntity}.
 */
@Repository
public interface ModuleJpaRepository extends JpaRepository<ModuleJpaEntity, UUID> {

    @Query("SELECT m FROM ModuleJpaEntity m WHERE m.id = :id AND m.deletedAt IS NULL")
    Optional<ModuleJpaEntity> findActiveById(@Param("id") UUID id);

    @Query("SELECT m FROM ModuleJpaEntity m " +
           "WHERE m.courseReference.id = :courseReferenceId AND m.deletedAt IS NULL " +
           "ORDER BY m.displayOrder ASC")
    List<ModuleJpaEntity> findActiveByCourseReferenceIdOrderByDisplayOrder(
            @Param("courseReferenceId") UUID courseReferenceId);

    @Query("SELECT m FROM ModuleJpaEntity m " +
           "WHERE m.courseReference.id = :courseReferenceId AND m.deletedAt IS NULL " +
           "ORDER BY m.displayOrder ASC")
    Page<ModuleJpaEntity> findActiveByCourseReferenceId(
            @Param("courseReferenceId") UUID courseReferenceId, Pageable pageable);

    /** Used to detect order conflicts before inserting/updating. */
    boolean existsByCourseReference_IdAndDisplayOrderAndDeletedAtIsNull(
            UUID courseReferenceId, Integer displayOrder);

    @Query("SELECT COALESCE(MAX(m.displayOrder), -1) FROM ModuleJpaEntity m " +
           "WHERE m.courseReference.id = :courseReferenceId AND m.deletedAt IS NULL")
    int findMaxDisplayOrderByCourseReferenceId(@Param("courseReferenceId") UUID courseReferenceId);

    @Modifying
    @Query("UPDATE ModuleJpaEntity m SET m.displayOrder = m.displayOrder - 1 " +
           "WHERE m.courseReference.id = :courseReferenceId " +
           "AND m.displayOrder > :deletedOrder AND m.deletedAt IS NULL")
    void decrementOrderAfterDelete(@Param("courseReferenceId") UUID courseReferenceId,
                                   @Param("deletedOrder") int deletedOrder);

    long countByCourseReference_IdAndDeletedAtIsNull(UUID courseReferenceId);
}
