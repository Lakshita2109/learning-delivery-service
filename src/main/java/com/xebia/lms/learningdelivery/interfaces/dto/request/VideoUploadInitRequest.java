package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request to initiate a video upload for a lesson.
 *
 * <p>Flow:
 * <ol>
 *   <li>Trainer calls {@code POST /api/v1/videos/upload-init} with this body.</li>
 *   <li>Service creates a {@code PENDING} video record and returns a presigned PUT URL.</li>
 *   <li>Trainer uploads the MP4 directly to S3 via {@code HTTP PUT}.</li>
 *   <li>Trainer calls {@code POST /api/v1/videos/{videoId}/complete-upload} to trigger conversion.</li>
 * </ol>
 */
@Schema(description = "Initiate a video upload for a lesson (TRAINER/ADMIN)")
public record VideoUploadInitRequest(

        @Schema(description = "Lesson this video belongs to", required = true)
        @NotNull(message = "lessonId is required")
        UUID lessonId,

        @Schema(description = "Original filename, e.g. lecture-week1.mp4", required = true)
        @NotBlank(message = "originalFilename must not be blank")
        @Size(max = 512)
        String originalFilename,

        @Schema(description = "MIME type of the video, e.g. video/mp4", required = true)
        @NotBlank(message = "mimeType must not be blank")
        @Size(max = 128)
        String mimeType,

        @Schema(description = "File size in bytes (used for pre-validation)", required = true)
        @NotNull(message = "fileSizeBytes is required")
        @Positive(message = "fileSizeBytes must be positive")
        Long fileSizeBytes
) {}
