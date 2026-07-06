package com.xebia.lms.learningdelivery.application.video;

import com.xebia.lms.learningdelivery.application.port.EventPublisherPort;
import com.xebia.lms.learningdelivery.config.properties.VideoProperties;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.domain.video.ConversionJobStatus;
import com.xebia.lms.learningdelivery.domain.video.VideoResolution;
import com.xebia.lms.learningdelivery.domain.video.VideoStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ConversionJobJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.VideoJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.VideoRenditionJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.ConversionJobJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.VideoJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.VideoRenditionJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.video.HlsPackager;
import com.xebia.lms.learningdelivery.util.JsonUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Application-layer orchestrator for the FFmpeg video conversion pipeline.
 *
 * <p>Called by {@link com.xebia.lms.learningdelivery.infrastructure.video.VideoConversionWorker}
 * to process a single conversion job. Manages all database state transitions and
 * delegates the actual packaging to {@link HlsPackager}.
 *
 * <p>State machine:
 * <pre>
 * QUEUED → PROCESSING → COMPLETED (video becomes READY)
 *                    → FAILED (retry up to maxRetries)
 *                    → DEAD_LETTER (video becomes FAILED)
 * </pre>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoConversionUseCase {

    private final VideoJpaRepository videoRepository;
    private final VideoRenditionJpaRepository renditionRepository;
    private final ConversionJobJpaRepository conversionJobRepository;
    private final HlsPackager hlsPackager;
    private final EventPublisherPort eventPublisher;
    private final VideoProperties videoProperties;
    private final JsonUtil jsonUtil;

    @Value("${app.aws.s3.bucket-name}")
    private String bucket;

    /**
     * Processes one conversion job end-to-end.
     * This method is designed to be called once per job per worker tick.
     *
     * <p><strong>Not {@code @Transactional}</strong>: the FFmpeg execution is long-running
     * and must not hold a DB transaction open. Each DB write uses its own short transaction.
     *
     * @param jobId UUID of the conversion job to process
     */
    public void processJob(UUID jobId) {
        // Mark job as PROCESSING
        ConversionJobJpaEntity job = markProcessing(jobId);
        VideoJpaEntity video = job.getVideo();

        log.info("VideoConversion START: jobId={} videoId={}", jobId, video.getId());

        try {
            // Execute FFmpeg + S3 upload (long-running, outside any transaction)
            HlsPackager.PackagingResult result = hlsPackager.packageVideo(
                    video.getId().toString(),
                    video.getOriginalS3Bucket(),
                    video.getOriginalS3Key(),
                    bucket,
                    video.getHlsS3Prefix()
            );

            // Persist renditions and mark completed
            markCompleted(job, video, result);
            log.info("VideoConversion COMPLETE: jobId={} videoId={} files={}",
                    jobId, video.getId(), result.uploadedS3Keys().size());

        } catch (Exception ex) {
            handleFailure(job, video, ex);
        }
    }

    // ── State transitions (each in own short transaction) ────────────────────

    @Transactional
    public ConversionJobJpaEntity markProcessing(UUID jobId) {
        // Use JOIN FETCH so video is eagerly loaded; after this @Transactional method
        // returns the entity is detached but the video field is already initialised,
        // preventing LazyInitializationException in the caller.
        ConversionJobJpaEntity job = conversionJobRepository.findByIdWithVideo(jobId)
                .orElseThrow(() -> new IllegalStateException("Job not found: " + jobId));
        job.setStatus(ConversionJobStatus.PROCESSING);
        job.setStartedAt(Instant.now());
        job.setUpdatedAt(Instant.now());
        return conversionJobRepository.save(job);
    }

    @Transactional
    public void markCompleted(ConversionJobJpaEntity job,
                               VideoJpaEntity video,
                               HlsPackager.PackagingResult result) {
        // Persist rendition metadata
        List<VideoProperties.ResolutionProfile> profiles =
                videoProperties.video().hls().resolutions();

        for (int i = 0; i < profiles.size(); i++) {
            VideoProperties.ResolutionProfile profile = profiles.get(i);
            VideoResolution resolution = resolveEnum(profile.label());
            // FFmpeg replaces %v with the stream index (0, 1, 2…), so the S3 key
            // uses the numeric index — NOT the label — to match actual HLS output.
            String playlistKey = video.getHlsS3Prefix() + i + "/playlist.m3u8";

            renditionRepository.save(VideoRenditionJpaEntity.builder()
                    .video(video)
                    .resolution(resolution)
                    .playlistS3Key(playlistKey)
                    .bandwidthBps(resolution.getDefaultBandwidthBps())
                    .width(profile.width())
                    .height(profile.height())
                    .build());
        }

        // Update video status
        video.setStatus(VideoStatus.READY);
        videoRepository.save(video);

        // Update job status
        job.setStatus(ConversionJobStatus.COMPLETED);
        job.setCompletedAt(Instant.now());
        job.setUpdatedAt(Instant.now());
        conversionJobRepository.save(job);

        // Publish domain event via outbox
        eventPublisher.publish("VIDEO", video.getId(), "VideoReadyEvent",
                jsonUtil.toJson(Map.of(
                        "videoId", video.getId().toString(),
                        "lessonId", video.getLessonId().toString()
                )));
    }

    @Transactional
    public void handleFailure(ConversionJobJpaEntity job, VideoJpaEntity video, Exception ex) {
        int newAttempts = job.getAttempts() + 1;
        int maxRetries = videoProperties.video().conversion().maxRetries();
        long retryDelay = videoProperties.video().conversion().retryDelaySeconds();

        log.error("VideoConversion FAILED: jobId={} videoId={} attempt={} error={}",
                job.getId(), video.getId(), newAttempts, ex.getMessage(), ex);

        job.setAttempts(newAttempts);
        job.setErrorMessage(truncate(ex.getMessage(), 4000));
        job.setUpdatedAt(Instant.now());

        if (newAttempts >= maxRetries) {
            job.setStatus(ConversionJobStatus.DEAD_LETTER);
            video.setStatus(VideoStatus.FAILED);
            videoRepository.save(video);
            log.error("VideoConversion DEAD_LETTER: jobId={} videoId={}", job.getId(), video.getId());
        } else {
            job.setStatus(ConversionJobStatus.FAILED);
            job.setNextAttemptAt(Instant.now().plus(Duration.ofSeconds(retryDelay * newAttempts)));
        }

        conversionJobRepository.save(job);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private VideoResolution resolveEnum(String label) {
        return switch (label.toLowerCase()) {
            case "360p" -> VideoResolution.P360;
            case "480p" -> VideoResolution.P480;
            case "720p" -> VideoResolution.P720;
            case "1080p" -> VideoResolution.P1080;
            default -> throw new IllegalArgumentException("Unknown resolution label: " + label);
        };
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
