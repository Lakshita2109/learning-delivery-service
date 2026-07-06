package com.xebia.lms.learningdelivery.domain.video;

/**
 * Lifecycle state of a video asset.
 *
 * <pre>
 * PENDING ──(upload complete)──► PROCESSING ──(FFmpeg success)──► READY
 *                                           └──(all retries fail)──► FAILED
 * </pre>
 */
public enum VideoStatus {
    /** Presigned upload URL issued; awaiting the trainer's S3 PUT. */
    PENDING,
    /** ConversionJob picked up; FFmpeg executing. */
    PROCESSING,
    /** HLS output uploaded to S3; available for learner streaming. */
    READY,
    /** All conversion retry attempts exhausted. */
    FAILED
}
