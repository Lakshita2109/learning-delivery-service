package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import com.xebia.lms.learningdelivery.domain.shared.BaseAuditableEntity;
import com.xebia.lms.learningdelivery.domain.video.VideoStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * JPA entity for the {@code video} table.
 *
 * <p>Tracks a trainer-uploaded MP4 and its HLS conversion state.
 * {@link #lessonId} is a soft reference (plain UUID, no FK) to a lesson
 * in the {@code lesson} table — this service owns the video domain, but
 * the lesson references the video by ID only.
 *
 * <p>Raw S3 keys ({@link #originalS3Key}, {@link #hlsS3Prefix}) are
 * NEVER returned in any learner-facing API response (SDD BR-G5).
 * Streaming access is via signed manifest URLs only.
 */
@Entity
@Table(name = "video")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "renditions")
@EqualsAndHashCode(of = "id", callSuper = false)
public class VideoJpaEntity extends BaseAuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /**
     * Soft reference to the owning lesson. No FK constraint — this allows the
     * video to outlive a lesson soft-delete for data-recovery purposes.
     */
    @Column(name = "lesson_id", nullable = false)
    private UUID lessonId;

    /** Private S3 bucket — never exposed to clients. */
    @Column(name = "original_s3_bucket", nullable = false, length = 255)
    private String originalS3Bucket;

    /** S3 key of the uploaded MP4. Never exposed to learners. */
    @Column(name = "original_s3_key", nullable = false, length = 1024)
    private String originalS3Key;

    /**
     * S3 key prefix under which all HLS files are stored after conversion.
     * Example: {@code videos/{videoId}/hls/}
     * Null until conversion completes.
     */
    @Column(name = "hls_s3_prefix", length = 1024)
    private String hlsS3Prefix;

    @Column(name = "original_filename", nullable = false, length = 512)
    private String originalFilename;

    @Column(name = "mime_type", nullable = false, length = 128)
    private String mimeType;

    @Column(name = "file_size_bytes", nullable = false)
    private Long fileSizeBytes;

    /** Total duration in seconds; populated by FFmpeg after conversion. */
    @Column(name = "duration_seconds", precision = 12, scale = 3)
    private BigDecimal durationSeconds;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 16)
    @Builder.Default
    private VideoStatus status = VideoStatus.PENDING;

    @OneToMany(mappedBy = "video", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<VideoRenditionJpaEntity> renditions = new ArrayList<>();

    /** Convenience check for streaming eligibility. */
    public boolean isReady() {
        return VideoStatus.READY.equals(this.status);
    }
}
