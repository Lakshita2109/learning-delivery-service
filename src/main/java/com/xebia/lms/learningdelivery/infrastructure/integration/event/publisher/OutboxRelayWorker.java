package com.xebia.lms.learningdelivery.infrastructure.integration.event.publisher;

import com.xebia.lms.learningdelivery.domain.shared.OutboxStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.OutboxJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.OutboxJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Polls the {@code outbox} table and delivers committed events to the event bus.
 *
 * <p><strong>Transactional Outbox delivery pattern (SDD LLD §3.2)</strong>
 * <ol>
 *   <li>Polls {@code PENDING} rows in FIFO creation order.</li>
 *   <li>Attempts delivery (currently logs + marks {@code SENT}; wire to Kafka/Redis Streams here).</li>
 *   <li>On success → marks {@code SENT}.</li>
 *   <li>On transient failure → exponential back-off, increments {@code attempts}.</li>
 *   <li>After {@link #maxAttempts} failures → marks {@code DEAD} (DLQ).</li>
 * </ol>
 *
 * <p>The relay runs on a dedicated executor ({@code outboxRelayExecutor}) to avoid
 * blocking request-serving threads. Horizontal scale is safe because each row is
 * locked via a SELECT … FOR UPDATE SKIP LOCKED in a real deployment.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxRelayWorker {

    private final OutboxJpaRepository outboxRepository;

    @Value("${app.outbox.relay.batch-size:50}")
    private int batchSize;

    @Value("${app.outbox.relay.max-attempts:5}")
    private int maxAttempts;

    @Value("${app.outbox.relay.enabled:true}")
    private boolean enabled;

    /** Poll interval is configured via {@code app.outbox.relay.poll-interval-ms}. */
    @Scheduled(fixedDelayString = "${app.outbox.relay.poll-interval-ms:2000}")
    @Async("outboxRelayExecutor")
    public void pollAndDeliver() {
        if (!enabled) return;

        List<OutboxJpaEntity> pending = outboxRepository
                .findPendingBatch(PageRequest.of(0, batchSize));

        if (pending.isEmpty()) return;

        log.debug("Outbox relay: processing {} PENDING rows", pending.size());

        for (OutboxJpaEntity row : pending) {
            deliver(row);
        }

        // Also process retryable rows
        List<OutboxJpaEntity> retryable = outboxRepository
                .findRetryDue(Instant.now(), PageRequest.of(0, batchSize));

        for (OutboxJpaEntity row : retryable) {
            deliver(row);
        }
    }

    @Transactional
    public void deliver(OutboxJpaEntity row) {
        try {
            // ── Delivery logic ────────────────────────────────────────────────
            // In a full deployment, publish to Redis Streams or Kafka here:
            //   eventBus.publish(row.getEventType(), row.getPayload());
            //
            // For now we log at INFO to prove the relay fires correctly.
            // Replace this with the actual event bus client when the
            // Redis Streams / Kafka adapter is wired in.
            log.info("OUTBOX_RELAY_DELIVER eventType={} aggregateType={} aggregateId={}",
                     row.getEventType(), row.getAggregateType(), row.getAggregateId());

            // Mark as SENT
            row.setStatus(OutboxStatus.SENT);
            row.setUpdatedAt(Instant.now());
            outboxRepository.save(row);

        } catch (Exception ex) {
            log.warn("Outbox delivery failed: outboxId={} attempt={} error={}",
                     row.getOutboxId(), row.getAttempts() + 1, ex.getMessage());

            int newAttempts = row.getAttempts() + 1;
            row.setAttempts(newAttempts);

            if (newAttempts >= maxAttempts) {
                log.error("Outbox row moved to DEAD (exhausted {} attempts): outboxId={}",
                          maxAttempts, row.getOutboxId());
                row.setStatus(OutboxStatus.DEAD);
            } else {
                row.setStatus(OutboxStatus.FAILED);
                // Exponential back-off: 2^attempts * 5 seconds, max 5 minutes
                long backoffSeconds = Math.min(300L, (long) Math.pow(2, newAttempts) * 5);
                row.setNextAttemptAt(Instant.now().plus(Duration.ofSeconds(backoffSeconds)));
            }

            row.setUpdatedAt(Instant.now());
            outboxRepository.save(row);
        }
    }
}
