package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * JPA entity for the {@code bookmark} table.
 *
 * <p>Lightweight navigation marker anchored to a specific timestamp in a lesson.
 * Distinct from {@link StudentNoteJpaEntity}: no body text, optimised for quick navigation.
 */
@Entity
@Table(name = "bookmark")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "lesson")
@EqualsAndHashCode(of = "id", callSuper = false)
public class BookmarkJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "learner_id", nullable = false)
    private UUID learnerId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lesson_id", nullable = false)
    private LessonJpaEntity lesson;

    @Column(name = "timestamp_seconds", nullable = false, precision = 10, scale = 3)
    private BigDecimal timestampSeconds;

    /** Optional display label for the bookmark (e.g. "Key concept"). */
    @Column(name = "label", length = 255)
    private String label;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Column(name = "deleted_at")
    private Instant deletedAt;

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
