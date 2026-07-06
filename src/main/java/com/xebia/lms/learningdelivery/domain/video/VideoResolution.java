package com.xebia.lms.learningdelivery.domain.video;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * HLS quality levels produced by the FFmpeg pipeline.
 * Enum values are stored as VARCHAR in PostgreSQL.
 */
@Getter
@RequiredArgsConstructor
public enum VideoResolution {
    P360(640,  360,   750_000, "360p"),
    P480(854,  480, 1_500_000, "480p"),
    P720(1280, 720, 3_000_000, "720p"),
    P1080(1920, 1080, 6_000_000, "1080p");

    private final int width;
    private final int height;
    private final int defaultBandwidthBps;
    private final String label;
}
