package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import com.xebia.lms.learningdelivery.domain.shared.OutboxStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

/**
 * JPA entity for the {@code outbox} table — Transactional Outbox pattern (SDD LLD §3.2).
 *
 * <p>Every domain event this service publishes is written to this table in the
 * <strong>same database transaction</strong> as the business state change.
 * A separate {@link com.xebia.lms.learningdelivery.infrastructure.integration.event.publisher.OutboxRelayWorker}
 * polls {@link OutboxStatus#PENDING} rows and delivers them to the event bus.
 */
@Entity
@Table(name = "outbox")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(of = "outboxId", callSuper = false)
public class OutboxJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "outbox_id", updatable = false, nullable = false)
    private UUID outboxId;

    /** e.g. "LESSON", "MODULE", "COURSE" */
    @Column(name = "aggregate_type", nullable = false, length = 64)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false)
    private UUID aggregateId;

    /** e.g. "LessonPublishedEvent" */
    @Column(name = "event_type", nullable = false, length = 96)
    private String eventType;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "payload", nullable = false, columnDefinition = "jsonb")
    private String payload;

    /** Unique key preventing duplicate event delivery by the relay. */
    @Column(name = "idempotency_key", nullable = false, unique = true, length = 120)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    @Builder.Default
    private OutboxStatus status = OutboxStatus.PENDING;

    @Column(name = "attempts", nullable = false)
    @Builder.Default
    private Integer attempts = 0;

    /** When {@code null}, the row is ready for immediate delivery. */
    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
