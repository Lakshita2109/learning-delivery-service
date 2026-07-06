package com.xebia.lms.learningdelivery.application.port;

import java.util.UUID;

/**
 * Output port for publishing domain events.
 *
 * <p>Implemented by {@link com.xebia.lms.learningdelivery.infrastructure.integration.event.publisher.OutboxEventWriter},
 * which writes the event to the {@code outbox} table in the <strong>same database transaction</strong>
 * as the business state change — the Transactional Outbox pattern (SDD LLD §3.2).
 *
 * <p>Callers must be inside an active {@code @Transactional} method.
 * The {@link com.xebia.lms.learningdelivery.infrastructure.integration.event.publisher.OutboxRelayWorker}
 * delivers committed rows to the event bus asynchronously.
 */
public interface EventPublisherPort {

    /**
     * Writes a domain event to the outbox table.
     *
     * @param aggregateType  e.g. "LESSON", "MODULE", "COURSE"
     * @param aggregateId    The UUID of the aggregate root
     * @param eventType      e.g. "LessonPublishedEvent"
     * @param payloadAsJson  JSON-serialised event payload
     */
    void publish(String aggregateType, UUID aggregateId, String eventType, String payloadAsJson);
}
