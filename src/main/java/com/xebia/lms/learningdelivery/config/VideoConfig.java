package com.xebia.lms.learningdelivery.config;

import com.xebia.lms.learningdelivery.config.properties.ApiProperties;
import com.xebia.lms.learningdelivery.config.properties.AsyncProperties;
import com.xebia.lms.learningdelivery.config.properties.AwsProperties;
import com.xebia.lms.learningdelivery.config.properties.CacheProperties;
import com.xebia.lms.learningdelivery.config.properties.CorsProperties;
import com.xebia.lms.learningdelivery.config.properties.RateLimitProperties;
import com.xebia.lms.learningdelivery.config.properties.SchedulerProperties;
import com.xebia.lms.learningdelivery.config.properties.VideoProperties;
import com.xebia.lms.learningdelivery.infrastructure.video.VideoConversionWorker;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Enables all {@code @ConfigurationProperties} beans from the
 * {@code config.properties} package, including {@link VideoProperties}.
 * {@code @ConfigurationProperties} bean and serves as the anchor
 * for video-pipeline infrastructure configuration.
 *
 * <p>{@link VideoConversionWorker} scheduling is toggled via
 * {@code app.video.conversion.worker-enabled} (false in test profile).
 */
@Configuration
@EnableConfigurationProperties({
        VideoProperties.class,
        ApiProperties.class,
        AsyncProperties.class,
        AwsProperties.class,
        CacheProperties.class,
        CorsProperties.class,
        RateLimitProperties.class,
        SchedulerProperties.class
})
public class VideoConfig {
    // VideoProperties, FFmpegExecutor, HlsPackager, and VideoConversionWorker
    // are all @Component-annotated and picked up by component scan.
    // This class exists solely to bind VideoProperties from application.yml.
}
