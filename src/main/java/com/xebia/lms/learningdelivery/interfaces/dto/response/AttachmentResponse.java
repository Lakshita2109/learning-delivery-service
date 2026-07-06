package com.xebia.lms.learningdelivery.interfaces.dto.response;

import com.xebia.lms.learningdelivery.domain.attachment.AttachmentType;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Attachment metadata with a short-lived presigned access URL. "
        + "The raw S3 key is never exposed (SDD BR-G5).")
public record AttachmentResponse(
    @Schema(description = "Attachment UUID") UUID id,
    @Schema(description = "Parent lesson UUID") UUID lessonId,
    @Schema(description = "Attachment type") AttachmentType type,
    @Schema(description = "Display title") String title,
    @Schema(description = "Short-lived presigned S3 GET URL (TTL configured in app.aws.s3.presigned-url-ttl-minutes)")
    String presignedUrl,
    @Schema(description = "File size in bytes") Long fileSizeBytes,
    @Schema(description = "MIME type") String mimeType,
    @Schema(description = "Zero-based display order") int displayOrder,
    @Schema(description = "Upload timestamp (UTC)") Instant createdAt
) {}
