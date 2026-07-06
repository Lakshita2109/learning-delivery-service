package com.xebia.lms.learningdelivery.infrastructure.persistence.entity;

import com.xebia.lms.learningdelivery.domain.video.VideoResolution;
import jakarta.persistence.*;
import lombok.*;

import java.util.UUID;

/**
 * JPA entity for the {@code video_rendition} table.
 *
 * <p>One row per HLS quality variant produced by the FFmpeg pipeline.
 * {@link #playlistS3Key} is the S3 key of the variant {@code .m3u8} playlist;
 * it is never returned directly to learners — signed URLs are generated on demand.
 */
@Entity
@Table(name = "video_rendition")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(exclude = "video")
@EqualsAndHashCode(of = "id", callSuper = false)
public class VideoRenditionJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "video_id", nullable = false)
    private VideoJpaEntity video;

    @Enumerated(EnumType.STRING)
    @Column(name = "resolution", nullable = false, length = 8)
    private VideoResolution resolution;

    /** S3 key for this variant's {@code .m3u8} playlist. Never exposed to clients. */
    @Column(name = "playlist_s3_key", nullable = false, length = 1024)
    private String playlistS3Key;

    @Column(name = "bandwidth_bps", nullable = false)
    private Integer bandwidthBps;

    @Column(name = "width", nullable = false)
    private Integer width;

    @Column(name = "height", nullable = false)
    private Integer height;
}
