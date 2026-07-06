package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.domain.video.VideoStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.VideoJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link VideoJpaEntity}.
 */
@Repository
public interface VideoJpaRepository extends JpaRepository<VideoJpaEntity, UUID> {

    /**
     * Finds the active (non-FAILED) video for a lesson.
     * A lesson can have at most one active video at a time.
     */
    Optional<VideoJpaEntity> findByLessonIdAndStatusNot(UUID lessonId, VideoStatus excludedStatus);

    /** Finds a READY video for streaming — the common hot-path lookup. */
    @Query("SELECT v FROM VideoJpaEntity v WHERE v.lessonId = :lessonId AND v.status = :ready")
    Optional<VideoJpaEntity> findReadyByLessonId(
            @Param("lessonId") UUID lessonId,
            @Param("ready") com.xebia.lms.learningdelivery.domain.video.VideoStatus ready);

    boolean existsByLessonIdAndStatusNot(UUID lessonId, VideoStatus excludedStatus);
}
