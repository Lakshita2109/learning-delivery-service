package com.xebia.lms.learningdelivery.interfaces.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Presigned S3 PUT URL for direct client-to-S3 uploads")
public record PresignedUploadResponse(
    @Schema(description = "Presigned PUT URL. Upload the file directly to this URL "
            + "using HTTP PUT with the correct Content-Type header.") String uploadUrl,
    @Schema(description = "S3 object key; pass this back in CreateAttachmentRequest.s3Key "
            + "after the upload completes.") String s3Key,
    @Schema(description = "URL validity duration in minutes") int expiresInMinutes
) {}
