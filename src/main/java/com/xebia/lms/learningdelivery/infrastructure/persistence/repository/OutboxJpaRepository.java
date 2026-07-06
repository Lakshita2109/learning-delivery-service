package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.domain.shared.OutboxStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.OutboxJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface OutboxJpaRepository extends JpaRepository<OutboxJpaEntity, UUID>, org.springframework.data.jpa.repository.JpaSpecificationExecutor<OutboxJpaEntity> {

    /** Relay polling query: batch of PENDING rows ordered by creation time. */
    @Query("SELECT o FROM OutboxJpaEntity o WHERE o.status = 'PENDING' " +
           "ORDER BY o.createdAt ASC")
    List<OutboxJpaEntity> findPendingBatch(org.springframework.data.domain.Pageable pageable);

    /** Retry-due rows: FAILED rows whose next attempt time has elapsed. */
    @Query("SELECT o FROM OutboxJpaEntity o WHERE o.status = 'FAILED' " +
           "AND o.nextAttemptAt <= :now ORDER BY o.nextAttemptAt ASC")
    List<OutboxJpaEntity> findRetryDue(@Param("now") Instant now,
                                       org.springframework.data.domain.Pageable pageable);

    boolean existsByIdempotencyKey(String idempotencyKey);

    @Modifying
    @Query("UPDATE OutboxJpaEntity o SET o.status = :status, o.updatedAt = :now " +
           "WHERE o.outboxId = :id")
    void updateStatus(@Param("id") UUID id,
                      @Param("status") OutboxStatus status,
                      @Param("now") Instant now);
}
