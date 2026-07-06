package com.xebia.lms.learningdelivery.interfaces.dto.request;

import com.xebia.lms.learningdelivery.domain.attachment.AttachmentType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to register a new attachment for a lesson. "
        + "The client obtains a presigned PUT URL from /presign-upload first, "
        + "uploads directly to S3, then calls this endpoint to register the metadata.")
public record CreateAttachmentRequest(

    @Schema(description = "Attachment display title", example = "Lecture Slides Week 1", required = true)
    @NotBlank(message = "title must not be blank")
    @Size(max = 255, message = "title must not exceed 255 characters")
    String title,

    @Schema(description = "Attachment type", required = true)
    @NotNull(message = "type is required")
    AttachmentType type,

    @Schema(description = "S3 object key returned by the upload presign flow", required = true)
    @NotBlank(message = "s3Key must not be blank")
    String s3Key,

    @Schema(description = "File size in bytes")
    @Positive(message = "fileSizeBytes must be positive")
    Long fileSizeBytes,

    @Schema(description = "MIME type of the uploaded file", example = "application/pdf")
    @Size(max = 128)
    String mimeType,

    @Schema(description = "Zero-based display order among lesson attachments")
    Integer displayOrder
) {}
