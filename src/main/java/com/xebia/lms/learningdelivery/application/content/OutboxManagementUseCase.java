package com.xebia.lms.learningdelivery.application.content;

import com.xebia.lms.learningdelivery.domain.shared.AuditAction;
import com.xebia.lms.learningdelivery.domain.shared.OutboxStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.AuditLogJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.OutboxJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.AuditLogJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.OutboxJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.exception.ConflictException;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Use case for managing the transactional outbox (SDD LLD §3.2).
 *
 * <p>Provides admin-only operations for:
 * <ul>
 *   <li>Listing DEAD-letter outbox entries that failed all retry attempts</li>
 *   <li>Replaying a dead-letter entry (resets to PENDING for the relay worker)</li>
 *   <li>Purging acknowledged SENT entries older than a threshold</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxManagementUseCase {

    private final OutboxJpaRepository  outboxRepository;
    private final AuditLogJpaRepository auditLogRepository;

    /**
     * Lists outbox entries with a specific status (DEAD, FAILED, PENDING, SENT).
     * Admin only.
     */
    @Transactional(readOnly = true)
    public Page<OutboxJpaEntity> listByStatus(OutboxStatus status,
                                               int page, int size,
                                               AuthenticatedPrincipal principal) {
        requireAdmin(principal);
        Pageable pageable = PageRequest.of(page, Math.min(size, 100));
        return outboxRepository.findAll(
                (root, query, cb) -> cb.equal(root.get("status"), status),
                pageable);
    }

    /**
     * Replays a DEAD-letter outbox entry by resetting it to PENDING so the
     * relay worker picks it up on the next poll cycle.
     *
     * <p>Also resets attempt count and clears {@code nextAttemptAt} so the
     * worker picks it up immediately.
     *
     * @param outboxId  UUID of the outbox entry to replay
     * @param principal must be ADMIN
     */
    @Transactional
    public void replay(UUID outboxId, AuthenticatedPrincipal principal) {
        requireAdmin(principal);

        OutboxJpaEntity entry = outboxRepository.findById(outboxId)
                .orElseThrow(() -> new ResourceNotFoundException("OutboxEntry", outboxId));

        if (entry.getStatus() != OutboxStatus.DEAD) {
            throw new ConflictException(
                    "Only DEAD outbox entries can be replayed. Current status: "
                    + entry.getStatus());
        }

        entry.setStatus(OutboxStatus.PENDING);
        entry.setAttempts(0);
        entry.setNextAttemptAt(null);
        entry.setUpdatedAt(Instant.now());
        outboxRepository.save(entry);

        // Audit the replay action
        auditLogRepository.save(AuditLogJpaEntity.builder()
                .entityType("OUTBOX")
                .entityId(outboxId)
                .action(AuditAction.DLQ_REPLAYED)
                .actorId(principal.userId())
                .occurredAt(Instant.now())
                .build());

        log.info("Outbox DLQ entry replayed: outboxId={} eventType={} by={}",
                 outboxId, entry.getEventType(), principal.userId());
    }

    /**
     * Returns the count of entries by status for monitoring dashboards.
     */
    @Transactional(readOnly = true)
    public Map<String, Long> statusSummary(AuthenticatedPrincipal principal) {
        requireAdmin(principal);
        return Map.of(
                "PENDING",    outboxRepository.count(
                        (r, q, cb) -> cb.equal(r.get("status"), OutboxStatus.PENDING)),
                "FAILED",     outboxRepository.count(
                        (r, q, cb) -> cb.equal(r.get("status"), OutboxStatus.FAILED)),
                "DEAD",       outboxRepository.count(
                        (r, q, cb) -> cb.equal(r.get("status"), OutboxStatus.DEAD)),
                "SENT",       outboxRepository.count(
                        (r, q, cb) -> cb.equal(r.get("status"), OutboxStatus.SENT))
        );
    }

    private void requireAdmin(AuthenticatedPrincipal principal) {
        if (!principal.isAdmin()) {
            throw new ForbiddenException("Only ADMIN may manage the outbox.");
        }
    }
}
