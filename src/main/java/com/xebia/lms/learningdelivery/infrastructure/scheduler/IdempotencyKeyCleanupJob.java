package com.xebia.lms.learningdelivery.infrastructure.scheduler;

import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.IdempotencyKeyJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Purges expired {@code idempotency_key} rows from the database.
 *
 * <p>Rows expire after {@code app.idempotency.ttl-minutes} (default 24 hours).
 * This job prevents unbounded table growth by deleting rows where
 * {@code expires_at <= now}.
 *
 * <p>Runs daily at 02:00 by default (configurable via
 * {@code app.scheduler.idempotency-cleanup.cron}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IdempotencyKeyCleanupJob {

    private final IdempotencyKeyJpaRepository idempotencyKeyRepository;

    @Value("${app.scheduler.idempotency-cleanup.enabled:true}")
    private boolean enabled;

    @Scheduled(cron = "${app.scheduler.idempotency-cleanup.cron:0 0 2 * * *}")
    @Transactional
    public void purgeExpiredKeys() {
        if (!enabled) return;

        int deleted = idempotencyKeyRepository.deleteExpired(Instant.now());
        log.info("IdempotencyKeyCleanupJob: purged {} expired idempotency key row(s)", deleted);
    }
}
