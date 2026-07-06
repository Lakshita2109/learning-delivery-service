package com.xebia.lms.learningdelivery.application.video;

import com.xebia.lms.learningdelivery.application.port.EnrollmentCheckPort;
import com.xebia.lms.learningdelivery.application.port.StoragePort;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.VideoJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.WatchProgressJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.VideoJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.WatchProgressJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.response.StreamingManifestResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

/**
 * Use case for HLS video streaming — the only path through which learners
 * access video content.
 *
 * <p><strong>Security model</strong>:
 * <ul>
 *   <li>Only enrolled learners may stream a lesson's video.</li>
 *   <li>Only {@link com.xebia.lms.learningdelivery.domain.video.VideoStatus#READY} videos are served.</li>
 *   <li>Raw S3 keys are <em>never</em> returned to any client (SDD BR-G5).</li>
 *   <li>Every request to this use case re-validates enrollment — the controller
 *       calls this on every individual m3u8 file and every segment redirect.</li>
 * </ul>
 *
 * <p><strong>HLS URL rewriting</strong>:
 * FFmpeg outputs HLS files with numeric stream-index directories ({@code 0/}, {@code 1/}, …).
 * When serving a playlist, this service rewrites all relative paths in the m3u8 content
 * to point back to the {@link com.xebia.lms.learningdelivery.interfaces.rest.v1.streaming.StreamingController}
 * proxy endpoint so that the HLS player fetches every subsequent playlist and segment
 * through the service (enabling per-request enrollment checks).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StreamingUseCase {

    private final LessonJpaRepository       lessonRepository;
    private final VideoJpaRepository        videoRepository;
    private final WatchProgressJpaRepository watchProgressRepository;
    private final EnrollmentCheckPort       enrollmentCheckPort;
    private final StoragePort               storagePort;
    private final S3Client                  s3Client;

    @Value("${app.aws.s3.bucket-name}")
    private String bucket;

    /** Presigned URL TTL for .ts segments: long enough for the player to buffer. */
    private static final Duration SEGMENT_URL_TTL = Duration.ofMinutes(30);

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Returns the master playlist URL and resume position for a learner.
     *
     * <p>The {@code masterPlaylistUrl} points to this service's proxy endpoint
     * ({@code /api/v1/stream/lessons/{id}/hls/master.m3u8}), not to S3 directly.
     */
    @Transactional(readOnly = true)
    public StreamingManifestResponse getManifest(UUID lessonId,
                                                   AuthenticatedPrincipal principal,
                                                   String baseUrl) {
        requireLearner(principal);

        LessonJpaEntity lesson = requirePublishedLesson(lessonId);
        requireEnrolled(principal.userId(),
                lesson.getModule().getCourseReference().getExternalCourseId());

        VideoJpaEntity video = videoRepository.findReadyByLessonId(lessonId, com.xebia.lms.learningdelivery.domain.video.VideoStatus.READY)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No published video is available for lesson " + lessonId
                        + ". The video may still be processing or conversion has not yet completed."));

        double resumeSeconds = watchProgressRepository
                .findByLearnerIdAndLesson_Id(principal.userId(), lessonId)
                .map(WatchProgressJpaEntity::getLastPositionSeconds)
                .map(BigDecimal::doubleValue)
                .orElse(0.0);

        // The master playlist URL routes through this service's proxy endpoint.
        String masterPlaylistUrl = baseUrl
                + "/api/v1/stream/lessons/" + lessonId
                + "/hls/master.m3u8";

        log.debug("Streaming manifest: lessonId={} learnerId={} videoId={} resumeAt={}s",
                lessonId, principal.userId(), video.getId(), resumeSeconds);

        return new StreamingManifestResponse(lessonId, video.getId(),
                masterPlaylistUrl, resumeSeconds);
    }

    /**
     * Fetches an HLS playlist file from S3 and rewrites all embedded URLs to
     * point to this service's proxy endpoint.
     *
     * <p>Handles both master playlists ({@code master.m3u8}) and variant
     * playlists ({@code 0/playlist.m3u8}, {@code 1/playlist.m3u8}, …).
     *
     * @param lessonId  the lesson this playlist belongs to
     * @param hlsPath   relative path within the HLS prefix, e.g. {@code master.m3u8}
     *                  or {@code 0/playlist.m3u8}
     * @param principal the authenticated learner (enrollment validated here)
     * @param baseUrl   the service's externally-visible base URL
     * @return          rewritten m3u8 content ready to return to the HLS player
     */
    @Transactional(readOnly = true)
    public String servePlaylist(UUID lessonId, String hlsPath,
                                 AuthenticatedPrincipal principal, String baseUrl) {
        requireLearner(principal);
        validateEnrollmentForLesson(lessonId, principal.userId());

        VideoJpaEntity video = requireReadyVideo(lessonId);
        String s3Key = video.getHlsS3Prefix() + hlsPath;
        String rawContent = fetchS3TextContent(bucket, s3Key);

        return rewritePlaylist(rawContent, lessonId, hlsPath, baseUrl);
    }

    /**
     * Generates a fresh presigned S3 GET URL for one HLS {@code .ts} segment,
     * after re-validating enrollment.
     *
     * <p>The caller (controller) redirects the HLS player to this URL with
     * HTTP 302. The URL is valid for {@link #SEGMENT_URL_TTL}.
     *
     * @param lessonId  the lesson this segment belongs to
     * @param segPath   relative path of the segment, e.g. {@code 0/segment_000.ts}
     * @param principal the authenticated learner
     * @return          presigned S3 GET URL
     */
    @Transactional(readOnly = true)
    public String generateSegmentUrl(UUID lessonId, String segPath,
                                      AuthenticatedPrincipal principal) {
        requireLearner(principal);
        validateEnrollmentForLesson(lessonId, principal.userId());

        VideoJpaEntity video = requireReadyVideo(lessonId);
        String s3Key = video.getHlsS3Prefix() + segPath;

        log.debug("Segment presign: lessonId={} segPath={}", lessonId, segPath);
        return storagePort.generatePresignedGetUrl(bucket, s3Key, SEGMENT_URL_TTL);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    /**
     * Rewrites all URL-bearing lines in an HLS m3u8 file so that they point to
     * this service's proxy endpoints.
     *
     * <p><strong>Rewriting rules</strong>:
     * <ul>
     *   <li>Lines ending with {@code .m3u8} are rewritten to
     *       {@code {baseUrl}/api/v1/stream/lessons/{id}/hls/{resolvedPath}}</li>
     *   <li>Lines ending with {@code .ts} are rewritten to
     *       {@code {baseUrl}/api/v1/stream/lessons/{id}/hls/{resolvedPath}}</li>
     *   <li>Lines starting with {@code #} (HLS directives) are passed through unchanged.</li>
     * </ul>
     *
     * <p>Relative paths are resolved relative to the directory of {@code currentHlsPath}.
     * E.g. for {@code currentHlsPath = "0/playlist.m3u8"} and a line {@code segment_000.ts},
     * the resolved path is {@code 0/segment_000.ts}.
     */
    private String rewritePlaylist(String content, UUID lessonId,
                                    String currentHlsPath, String baseUrl) {
        String proxyBase = baseUrl + "/api/v1/stream/lessons/" + lessonId + "/hls/";

        // Directory of the current playlist (empty string for master.m3u8)
        String currentDir = currentHlsPath.contains("/")
                ? currentHlsPath.substring(0, currentHlsPath.lastIndexOf('/') + 1)
                : "";

        StringBuilder out = new StringBuilder();
        for (String rawLine : content.split("\n")) {
            String line = rawLine.trim();

            if (line.isEmpty() || line.startsWith("#")) {
                // HLS directives and blank lines pass through unchanged
                out.append(rawLine).append('\n');
            } else if (line.endsWith(".m3u8") || line.endsWith(".ts")) {
                // Resolve the path relative to the current playlist's directory,
                // then rewrite to point at our proxy endpoint.
                String resolved = resolveRelativePath(currentDir, line);
                out.append(proxyBase).append(resolved).append('\n');
            } else {
                // Any other non-directive line (unexpected) passes through unchanged
                out.append(rawLine).append('\n');
            }
        }
        return out.toString();
    }

    /**
     * Resolves a relative HLS path against the directory of the playlist that
     * contains it.
     *
     * <p>Examples:
     * <ul>
     *   <li>{@code currentDir=""}, {@code relativePath="0/playlist.m3u8"} → {@code "0/playlist.m3u8"}</li>
     *   <li>{@code currentDir="0/"}, {@code relativePath="segment_000.ts"} → {@code "0/segment_000.ts"}</li>
     * </ul>
     */
    private String resolveRelativePath(String currentDir, String relativePath) {
        if (relativePath.startsWith("/")) {
            // Absolute path — strip leading slash
            return relativePath.substring(1);
        }
        return currentDir + relativePath;
    }

    private String fetchS3TextContent(String s3Bucket, String s3Key) {
        try {
            byte[] bytes = s3Client.getObjectAsBytes(
                    GetObjectRequest.builder().bucket(s3Bucket).key(s3Key).build()
            ).asByteArray();
            return new String(bytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("HLS file not found in S3: s3://{}/{}", s3Bucket, s3Key);
            throw new ResourceNotFoundException(
                    "HLS resource not found. The video may not have finished processing.");
        }
    }

    private void validateEnrollmentForLesson(UUID lessonId, UUID learnerId) {
        LessonJpaEntity lesson = requirePublishedLesson(lessonId);
        requireEnrolled(learnerId,
                lesson.getModule().getCourseReference().getExternalCourseId());
    }

    private LessonJpaEntity requirePublishedLesson(UUID lessonId) {
        LessonJpaEntity lesson = lessonRepository.findActiveById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson", lessonId));
        if (!lesson.isPublished()) {
            throw new ResourceNotFoundException("Lesson", lessonId);
        }
        return lesson;
    }

    private VideoJpaEntity requireReadyVideo(UUID lessonId) {
        return videoRepository.findReadyByLessonId(lessonId, com.xebia.lms.learningdelivery.domain.video.VideoStatus.READY)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No ready video found for lesson " + lessonId));
    }

    private void requireEnrolled(UUID learnerId, UUID externalCourseId) {
        if (!enrollmentCheckPort.isEnrolled(learnerId, externalCourseId)) {
            throw new ForbiddenException(
                    "You are not enrolled in this course and cannot access its video content.");
        }
    }

    private void requireLearner(AuthenticatedPrincipal principal) {
        if (!principal.isLearner()) {
            throw new ForbiddenException(
                    "Video streaming is available to learners only.");
        }
    }
}
