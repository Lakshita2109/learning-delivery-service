package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import com.xebia.lms.learningdelivery.domain.shared.BaseAuditableEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JPA entity for the {@code course_reference} table.
 *
 * <p>Stores a lightweight, read-only cache of a course owned by the Course Service.
 * This service NEVER writes course business data — it only stores this reference
 * for local joins and display, refreshed via events or on-demand API calls.
 * No cross-module foreign key exists here; {@link #externalCourseId} is the
 * opaque UUID used to call back to Course Service when needed.
 */
@Entity
@Table(name = "course_reference")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "modules")
@EqualsAndHashCode(of = "id", callSuper = false)
public class CourseReferenceJpaEntity extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /**
     * The Course Service's primary key for this course.
     * Unique among active rows (partial unique index in Flyway migration).
     */
    @Column(name = "external_course_id", nullable = false, updatable = false)
    private UUID externalCourseId;

    /** Denormalised title copied from Course Service for display purposes. */
    @Column(name = "title_cache", nullable = false, length = 255)
    private String titleCache;

    /** Denormalised URL slug copied from Course Service. */
    @Column(name = "slug_cache", nullable = false, length = 255)
    private String slugCache;

    /**
     * Mirrors the Course Service's published flag.
     * When {@code false}, all lessons under this course must be hidden from learners
     * regardless of their individual workflow status.
     */
    @Column(name = "is_published_cache", nullable = false)
    private boolean publishedCache;

    /** Timestamp of the last sync with Course Service. */
    @Column(name = "last_synced_at", nullable = false)
    private Instant lastSyncedAt;

    /** Owned modules — loaded lazily to avoid N+1 on listing endpoints. */
    @OneToMany(mappedBy = "courseReference", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<ModuleJpaEntity> modules = new ArrayList<>();
}
