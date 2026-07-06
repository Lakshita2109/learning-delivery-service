package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.BookmarkJpaEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface BookmarkJpaRepository extends JpaRepository<BookmarkJpaEntity, UUID> {

    @Query("SELECT b FROM BookmarkJpaEntity b WHERE b.id = :id AND b.deletedAt IS NULL")
    Optional<BookmarkJpaEntity> findActiveById(@Param("id") UUID id);

    @Query("SELECT b FROM BookmarkJpaEntity b " +
           "WHERE b.learnerId = :learnerId AND b.lesson.id = :lessonId AND b.deletedAt IS NULL " +
           "ORDER BY b.timestampSeconds ASC")
    Page<BookmarkJpaEntity> findActiveByLearnerAndLesson(
            @Param("learnerId") UUID learnerId,
            @Param("lessonId") UUID lessonId,
            Pageable pageable);

    boolean existsByLearnerIdAndLesson_IdAndTimestampSecondsAndDeletedAtIsNull(
            UUID learnerId, UUID lessonId, BigDecimal timestampSeconds);
}
