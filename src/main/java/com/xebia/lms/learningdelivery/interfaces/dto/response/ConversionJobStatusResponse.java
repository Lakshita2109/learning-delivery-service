package com.xebia.lms.learningdelivery.interfaces.dto.response;

import com.xebia.lms.learningdelivery.domain.video.ConversionJobStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/**
 * Conversion job status response for trainer/admin polling.
 */
@Schema(description = "FFmpeg conversion job status")
public record ConversionJobStatusResponse(
        @Schema(description = "Conversion job UUID") UUID jobId,
        @Schema(description = "Video UUID") UUID videoId,
        @Schema(description = "Current job status") ConversionJobStatus status,
        @Schema(description = "Number of conversion attempts so far") int attempts,
        @Schema(description = "Error detail from the last failed attempt; null if successful") String errorMessage,
        @Schema(description = "When processing started; null if still queued") Instant startedAt,
        @Schema(description = "When processing completed; null if not finished") Instant completedAt
) {}
