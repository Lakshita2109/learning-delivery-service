package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.AttachmentJpaEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface AttachmentJpaRepository extends JpaRepository<AttachmentJpaEntity, UUID> {

    @Query("SELECT a FROM AttachmentJpaEntity a WHERE a.id = :id AND a.deletedAt IS NULL")
    Optional<AttachmentJpaEntity> findActiveById(@Param("id") UUID id);

    @Query("SELECT a FROM AttachmentJpaEntity a " +
           "WHERE a.lesson.id = :lessonId AND a.deletedAt IS NULL " +
           "ORDER BY a.displayOrder ASC")
    Page<AttachmentJpaEntity> findActiveByLessonId(
            @Param("lessonId") UUID lessonId, Pageable pageable);

    long countByLesson_IdAndDeletedAtIsNull(UUID lessonId);
}
