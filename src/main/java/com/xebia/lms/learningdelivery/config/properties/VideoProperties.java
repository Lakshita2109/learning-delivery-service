package com.xebia.lms.learningdelivery.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Video pipeline configuration bound from {@code app.video.*} and {@code app.ffmpeg.*}.
 */
@ConfigurationProperties(prefix = "app")
public record VideoProperties(
        VideoConfig video,
        FfmpegConfig ffmpeg
) {

    public record VideoConfig(
            String tempDir,
            long maxFileSizeBytes,
            List<String> allowedMimeTypes,
            ConversionConfig conversion,
            HlsConfig hls
    ) {}

    public record FfmpegConfig(
            String executable,
            int timeoutSeconds
    ) {}

    public record ConversionConfig(
            int maxRetries,
            int retryDelaySeconds,
            long workerPollIntervalMs,
            boolean workerEnabled
    ) {}

    public record HlsConfig(
            int segmentDurationSeconds,
            List<ResolutionProfile> resolutions
    ) {}

    public record ResolutionProfile(
            String label,
            int width,
            int height,
            String videoBitrate,
            String audioBitrate
    ) {}
}
