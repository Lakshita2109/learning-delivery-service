package com.xebia.lms.learningdelivery.interfaces.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

/**
 * Response to a video upload initiation request.
 *
 * <p>The trainer uses {@link #uploadUrl} to perform an HTTP PUT of the raw MP4
 * directly to S3. Once the PUT completes, they call
 * {@code POST /api/v1/videos/{videoId}/complete-upload} to trigger conversion.
 */
@Schema(description = "Video upload initialisation response with a presigned S3 PUT URL")
public record VideoUploadInitResponse(
        @Schema(description = "Internal video UUID; use in the complete-upload call") UUID videoId,
        @Schema(description = "Presigned S3 PUT URL — upload the MP4 directly here with HTTP PUT") String uploadUrl,
        @Schema(description = "URL expiry (UTC); upload must be completed before this time") Instant uploadUrlExpiresAt,
        @Schema(description = "Required Content-Type header for the PUT request") String requiredContentType
) {}
