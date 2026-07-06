package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseReferenceJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link CourseReferenceJpaEntity}.
 */
@Repository
public interface CourseReferenceJpaRepository extends JpaRepository<CourseReferenceJpaEntity, UUID> {

    Optional<CourseReferenceJpaEntity> findByExternalCourseIdAndDeletedAtIsNull(UUID externalCourseId);

    @Query("SELECT c FROM CourseReferenceJpaEntity c WHERE c.id = :id AND c.deletedAt IS NULL")
    Optional<CourseReferenceJpaEntity> findActiveById(@Param("id") UUID id);

    boolean existsByExternalCourseIdAndDeletedAtIsNull(UUID externalCourseId);
}
