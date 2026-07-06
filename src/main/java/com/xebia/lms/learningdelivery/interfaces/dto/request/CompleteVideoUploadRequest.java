package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Signals to the service that the trainer has finished uploading the MP4 to S3
 * and the video is ready to be queued for FFmpeg conversion.
 *
 * <p>This is a deliberate intent notification — the service does not poll S3
 * for upload completion; the trainer explicitly confirms it.
 */
@Schema(description = "Notify the service that the video file upload is complete and conversion may begin")
public record CompleteVideoUploadRequest(
        @Schema(description = "Optional ETag returned by S3 after the PUT — used for integrity verification",
                example = "\"d41d8cd98f00b204e9800998ecf8427e\"")
        String s3ETag
) {
    public CompleteVideoUploadRequest() {
        this(null);
    }
}
