package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import com.xebia.lms.learningdelivery.domain.attachment.AttachmentType;
import com.xebia.lms.learningdelivery.domain.shared.BaseAuditableEntity;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

/**
 * JPA entity for the {@code attachment} table.
 *
 * <p>Represents a non-video learning resource (PDF, slide, document) attached
 * to a lesson and stored in a private AWS S3 bucket. Learners access attachments
 * only via short-lived presigned GET URLs — the {@link #s3Key} is never returned
 * in any learner-facing API response.
 */
@Entity
@Table(name = "attachment")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "lesson")
@EqualsAndHashCode(of = "id", callSuper = false)
public class AttachmentJpaEntity extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lesson_id", nullable = false, updatable = false)
    private LessonJpaEntity lesson;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false, length = 16)
    private AttachmentType type;

    @Column(name = "title", nullable = false, length = 255)
    private String title;

    /** Private S3 bucket — never exposed to clients. */
    @Column(name = "s3_bucket", nullable = false, length = 255)
    private String s3Bucket;

    /**
     * Private S3 object key — never returned in learner-facing responses.
     * A presigned URL is generated per request with a short TTL.
     */
    @Column(name = "s3_key", nullable = false, length = 1024)
    private String s3Key;

    @Column(name = "file_size_bytes")
    private Long fileSizeBytes;

    @Column(name = "mime_type", length = 128)
    private String mimeType;

    @Column(name = "display_order", nullable = false)
    @Builder.Default
    private Integer displayOrder = 0;
}
