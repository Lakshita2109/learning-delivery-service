package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * JPA entity for the {@code watch_progress} table.
 *
 * <p>Tracks a learner's position and completion percentage within a lesson.
 * This is the highest-frequency write target in the service — upserted on every
 * progress ping — so it intentionally omits full audit fields (no created_by,
 * updated_by, version, deleted_at) to minimise row churn.
 *
 * <p>{@link #learnerId} is an opaque external UUID from the IAM Service.
 * No local FK constraint exists; the service never queries a local user table.
 */
@Entity
@Table(name = "watch_progress")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "lesson")
@EqualsAndHashCode(of = "id", callSuper = false)
public class WatchProgressJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /** External learner identity (IAM Service). No local FK. */
    @Column(name = "learner_id", nullable = false)
    private UUID learnerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lesson_id", nullable = false)
    private LessonJpaEntity lesson;

    /** Last known playback/reading position in seconds. */
    @Column(name = "last_position_seconds", nullable = false,
            precision = 10, scale = 3)
    @Builder.Default
    private BigDecimal lastPositionSeconds = BigDecimal.ZERO;

    /** Total lesson duration in seconds (null if not yet known). */
    @Column(name = "duration_seconds", precision = 10, scale = 3)
    private BigDecimal durationSeconds;

    /**
     * Percentage of lesson consumed, 0–100.
     * Used to determine completion when crossing
     * {@link com.xebia.lms.learningdelivery.constant.AppConstants#DEFAULT_COMPLETION_THRESHOLD_PERCENT}.
     */
    @Column(name = "percentage_watched", nullable = false,
            precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal percentageWatched = BigDecimal.ZERO;

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
