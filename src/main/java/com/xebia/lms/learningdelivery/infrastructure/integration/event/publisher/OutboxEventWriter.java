package com.xebia.lms.learningdelivery.infrastructure.integration.event.publisher;

import com.xebia.lms.learningdelivery.application.port.EventPublisherPort;
import com.xebia.lms.learningdelivery.domain.shared.OutboxStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.OutboxJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.OutboxJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Implements {@link EventPublisherPort} by writing events to the {@code outbox} table.
 *
 * <p><strong>Transactional Outbox Pattern (SDD LLD §3.2)</strong>
 * This component writes a row to the {@code outbox} table in the <em>same database
 * transaction</em> as the business state change it describes.  The caller MUST
 * be executing inside an active {@code @Transactional} method.  The commit of
 * that transaction is the durable signal that the event should be delivered.
 *
 * <p>A separate {@link OutboxRelayWorker} polls committed {@code PENDING} rows and
 * delivers them to the event bus asynchronously, keeping third-party failures off
 * the request path.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboxEventWriter implements EventPublisherPort {

    private final OutboxJpaRepository outboxRepository;

    /**
     * Writes a domain event to the outbox.
     *
     * <p><strong>Must be called within an active @Transactional method.</strong>
     * Committing the transaction persists both the business data and this outbox row
     * atomically, guaranteeing the event is never lost.
     *
     * @param aggregateType  e.g. "LESSON", "MODULE", "COURSE"
     * @param aggregateId    UUID of the aggregate root
     * @param eventType      e.g. "LessonPublishedEvent"
     * @param payloadAsJson  JSON-serialised event payload
     */
    @Override
    public void publish(String aggregateType, UUID aggregateId,
                        String eventType, String payloadAsJson) {
        String idempotencyKey = aggregateType + ":" + aggregateId + ":" + eventType
                + ":" + UUID.randomUUID();

        OutboxJpaEntity row = OutboxJpaEntity.builder()
                .aggregateType(aggregateType)
                .aggregateId(aggregateId)
                .eventType(eventType)
                .payload(payloadAsJson)
                .idempotencyKey(idempotencyKey)
                .status(OutboxStatus.PENDING)
                .attempts(0)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        outboxRepository.save(row);

        log.debug("Outbox row written: aggregateType={} aggregateId={} eventType={}",
                  aggregateType, aggregateId, eventType);
    }
}
