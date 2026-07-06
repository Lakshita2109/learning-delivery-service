package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * JPA entity for the {@code student_note} table.
 *
 * <p>Learner-private, timestamp-anchored text notes on a lesson.
 * Soft-deleted so history is preserved for analytics and potential future restore.
 */
@Entity
@Table(name = "student_note")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "lesson")
@EqualsAndHashCode(of = "id", callSuper = false)
public class StudentNoteJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "learner_id", nullable = false)
    private UUID learnerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lesson_id", nullable = false)
    private LessonJpaEntity lesson;

    /** Position in the lesson (seconds) to which this note is anchored. */
    @Column(name = "timestamp_seconds", nullable = false, precision = 10, scale = 3)
    @Builder.Default
    private BigDecimal timestampSeconds = BigDecimal.ZERO;

    @Column(name = "body", nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();

    /** Soft-delete marker. {@code null} = active. */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
