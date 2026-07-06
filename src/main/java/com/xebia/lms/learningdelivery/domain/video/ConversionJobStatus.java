package com.xebia.lms.learningdelivery.domain.video;

/**
 * Lifecycle state of an async FFmpeg conversion job.
 *
 * <pre>
 * QUEUED ──(worker picks up)──► PROCESSING ──(success)──► COMPLETED
 *                                           └──(failure, retries remain)──► FAILED (→ retry → QUEUED)
 *                                           └──(failure, no retries)──► DEAD_LETTER
 * </pre>
 */
public enum ConversionJobStatus {
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED,
    DEAD_LETTER
}
