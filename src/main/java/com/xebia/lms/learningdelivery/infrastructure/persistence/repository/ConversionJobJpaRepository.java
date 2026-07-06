package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.domain.video.ConversionJobStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ConversionJobJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Repository for {@link ConversionJobJpaEntity}.
 */
@Repository
public interface ConversionJobJpaRepository extends JpaRepository<ConversionJobJpaEntity, UUID> {

    Optional<ConversionJobJpaEntity> findByVideo_Id(UUID videoId);

    /**
     * Poll batch: jobs that are QUEUED and ready for immediate pickup.
     * Workers call this to claim jobs.
     */
    @Query(value = """
            SELECT * FROM conversion_job
            WHERE  status = 'QUEUED'
               AND (next_attempt_at IS NULL OR next_attempt_at <= :now)
            ORDER BY created_at ASC
            LIMIT  :limit
            """, nativeQuery = true)
    List<ConversionJobJpaEntity> findQueuedBatch(
            @Param("now") Instant now,
            @Param("limit") int limit);

    /**
     * FAILED jobs that are eligible for retry (back-off has elapsed).
     */
    @Query(value = """
            SELECT * FROM conversion_job
            WHERE  status = 'FAILED'
               AND next_attempt_at <= :now
            ORDER BY next_attempt_at ASC
            LIMIT  :limit
            """, nativeQuery = true)
    List<ConversionJobJpaEntity> findRetryDue(
            @Param("now") Instant now,
            @Param("limit") int limit);

    /**
     * Loads a job with the {@code video} association eagerly initialised
     * via {@code JOIN FETCH}, preventing {@link org.hibernate.LazyInitializationException}
     * when the entity is accessed after the transaction closes (e.g. in
     * {@link com.xebia.lms.learningdelivery.application.video.VideoConversionUseCase#processJob}).
     */
    @Query("SELECT j FROM ConversionJobJpaEntity j JOIN FETCH j.video WHERE j.id = :id")
    Optional<ConversionJobJpaEntity> findByIdWithVideo(@Param("id") UUID id);

}
