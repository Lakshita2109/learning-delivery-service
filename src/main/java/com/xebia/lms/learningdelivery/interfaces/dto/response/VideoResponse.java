package com.xebia.lms.learningdelivery.interfaces.dto.response;

import com.xebia.lms.learningdelivery.domain.video.VideoStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Video metadata response.
 *
 * <p>Raw S3 keys and bucket names are intentionally excluded from this DTO.
 * Learners access video content only through the Streaming API.
 */
@Schema(description = "Video metadata (without raw S3 paths)")
public record VideoResponse(
        @Schema(description = "Video UUID") UUID id,
        @Schema(description = "Lesson UUID this video is attached to") UUID lessonId,
        @Schema(description = "Original filename") String originalFilename,
        @Schema(description = "MIME type of the uploaded file") String mimeType,
        @Schema(description = "File size in bytes") Long fileSizeBytes,
        @Schema(description = "Duration in seconds; null until conversion completes") BigDecimal durationSeconds,
        @Schema(description = "Conversion status") VideoStatus status,
        @Schema(description = "Available HLS renditions; populated once READY") List<RenditionInfo> renditions,
        @Schema(description = "Upload timestamp (UTC)") Instant createdAt,
        @Schema(description = "Last update timestamp (UTC)") Instant updatedAt
) {
    @Schema(description = "HLS quality variant info")
    public record RenditionInfo(
            @Schema(description = "Resolution label, e.g. 720p") String resolution,
            @Schema(description = "Video width in pixels") int width,
            @Schema(description = "Video height in pixels") int height,
            @Schema(description = "Bandwidth in bits per second") int bandwidthBps
    ) {}
}
