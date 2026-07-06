package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import com.xebia.lms.learningdelivery.infrastructure.persistence.type.PostgreSQLEnumJdbcType;
import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.domain.shared.BaseAuditableEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JPA entity for the {@code lesson} table.
 *
 * <p>The atomic unit of learning content. Owns the Draft → Published workflow
 * (see {@link LessonWorkflowStatus}). Only {@link LessonWorkflowStatus#PUBLISHED}
 * lessons are visible to learners.
 *
 * <p>{@link #videoId} is a soft reference (UUID only, no FK) to a video asset
 * managed by the Video Pipeline (excluded from this implementation).
 */
@Entity
@Table(name = "lesson")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = {"module", "attachments", "watchProgresses", "notes", "bookmarks"})
@EqualsAndHashCode(of = "id", callSuper = false)
public class LessonJpaEntity extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "module_id", nullable = false, updatable = false)
    private ModuleJpaEntity module;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(name = "lesson_type", nullable = false)
    private LessonType lessonType;

    /** 0-based ordering within the parent module. Unique per module among active rows. */
    @Column(name = "display_order", nullable = false)
    private Integer displayOrder;

    @Enumerated(EnumType.STRING)
    @org.hibernate.annotations.JdbcType(PostgreSQLEnumJdbcType.class)
    @Column(name = "workflow_status", nullable = false)
    @Builder.Default
    private LessonWorkflowStatus workflowStatus = LessonWorkflowStatus.DRAFT;

    /**
     * Future timestamp at which this lesson transitions automatically to PUBLISHED.
     * Only valid when {@link #workflowStatus} is {@link LessonWorkflowStatus#APPROVED_SCHEDULED}.
     */
    @Column(name = "scheduled_publish_at")
    private Instant scheduledPublishAt;

    /** Set when the lesson first transitions to PUBLISHED. Never cleared. */
    @Column(name = "published_at")
    private Instant publishedAt;

    /** Reviewer's rejection/approval note. Populated on REJECTED transitions. */
    @Column(name = "reviewer_comment", columnDefinition = "TEXT")
    private String reviewerComment;

    /**
     * Soft reference to a video asset (Video Pipeline UUID).
     * No FK constraint — the Video Pipeline is deployed separately.
     */
    @Column(name = "video_id")
    private UUID videoId;

    @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<AttachmentJpaEntity> attachments = new ArrayList<>();

    @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<WatchProgressJpaEntity> watchProgresses = new ArrayList<>();

    @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<StudentNoteJpaEntity> notes = new ArrayList<>();

    @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<BookmarkJpaEntity> bookmarks = new ArrayList<>();

    /** Convenience: true only for learner-visible lessons. */
    public boolean isPublished() {
    return LessonWorkflowStatus.PUBLISHED.equals(this.workflowStatus)
            && getDeletedAt() == null;
}
}
