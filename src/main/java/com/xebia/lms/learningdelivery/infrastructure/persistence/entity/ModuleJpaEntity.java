package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import com.xebia.lms.learningdelivery.domain.shared.BaseAuditableEntity;
import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JPA entity for the {@code module} table.
 *
 * <p>Represents a logical grouping of lessons within a course reference.
 * {@code displayOrder} is unique per course among active (non-deleted) rows,
 * enforced by a partial unique index in the Flyway migration.
 */
@Entity
@Table(name = "module")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"courseReference", "lessons"})
@EqualsAndHashCode(of = "id", callSuper = false)
public class ModuleJpaEntity extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "course_reference_id", nullable = false, updatable = false)
    private CourseReferenceJpaEntity courseReference;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    /**
     * 0-based ordering position within the course.
     * Unique per course among active rows (partial unique index).
     */
    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    @OneToMany(mappedBy = "module", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<LessonJpaEntity> lessons = new ArrayList<>();
}
