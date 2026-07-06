package com.xebia.lms.learningdelivery.interfaces.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

/**
 * Response containing the URL to start HLS playback for a lesson.
 *
 * <p>The {@link #masterPlaylistUrl} points to the service's streaming proxy endpoint
 * ({@code /api/v1/stream/lessons/{lessonId}/hls/master.m3u8}), not to S3 directly.
 * The proxy rewrites variant playlist and segment URLs to enforce per-request
 * enrollment validation and generate fresh presigned S3 links for each segment.
 */
@Schema(description = "HLS streaming manifest URL for a published, converted lesson video")
public record StreamingManifestResponse(
        @Schema(description = "Lesson UUID") UUID lessonId,
        @Schema(description = "Video UUID") UUID videoId,
        @Schema(description = "URL of the HLS master playlist. "
                + "Pass this to an HLS-capable player (e.g. hls.js, native Safari).") String masterPlaylistUrl,
        @Schema(description = "Resume position in seconds from last watch_progress record; "
                + "0 if starting fresh") double resumePositionSeconds
) {}
