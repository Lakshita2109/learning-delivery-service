package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "Request for a presigned S3 PUT URL to upload an attachment")
public record PresignUploadRequest(

    @Schema(description = "Original file name", example = "slides.pdf", required = true)
    @NotBlank(message = "fileName must not be blank")
    @Size(max = 255)
    String fileName,

    @Schema(description = "MIME type of the file to be uploaded", example = "application/pdf")
    @Size(max = 128)
    String mimeType,

    @Schema(description = "File size in bytes (optional, for validation)")
    @Positive
    Long fileSizeBytes
) {}
