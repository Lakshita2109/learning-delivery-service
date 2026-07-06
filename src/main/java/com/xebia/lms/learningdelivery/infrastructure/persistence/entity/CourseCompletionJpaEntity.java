package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.UUID;

/**
 * JPA entity for the {@code course_completion} table.
 *
 * <p>Top-level roll-up created when all module completions exist for a learner
 * in a given course. Triggers the {@code CourseCompletedEvent} (via Outbox)
 * that Notification Service and Reporting Service consume.
 */
@Entity
@Table(name = "course_completion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(of = "id", callSuper = false)
public class CourseCompletionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "learner_id", nullable = false)
    private UUID learnerId;

    @Column(name = "course_reference_id", nullable = false)
    private UUID courseReferenceId;

    @Column(name = "completed_at", nullable = false)
    @Builder.Default
    private Instant completedAt = Instant.now();
}
