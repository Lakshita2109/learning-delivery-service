package com.xebia.lms.learningdelivery.integration;

import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.domain.video.VideoStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.*;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for the HLS streaming proxy controller.
 *
 * <p>Verifies that:
 * <ul>
 *   <li>Only enrolled learners can access streaming endpoints</li>
 *   <li>Manifest URL points to this service's proxy (not raw S3)</li>
 *   <li>Playlist proxy rewrites variant URLs correctly</li>
 *   <li>Segment proxy returns 302 to presigned S3 URL (never raw key)</li>
 *   <li>Admin/Trainer role is rejected with 403</li>
 *   <li>Non-READY video returns 404</li>
 * </ul>
 */
@DisplayName("Streaming API — Integration")
class StreamingControllerIT extends AbstractIntegrationTest {

    @Autowired CourseReferenceJpaRepository courseReferenceRepository;
    @Autowired ModuleJpaRepository          moduleRepository;
    @Autowired LessonJpaRepository          lessonRepository;
    @Autowired VideoJpaRepository           videoRepository;
    @Autowired WatchProgressJpaRepository   watchProgressRepository;

    @MockBean S3Client s3Client;

    private UUID learnerId;
    private LessonJpaEntity publishedLesson;
    private VideoJpaEntity  readyVideo;

    @BeforeEach
    void seed() {
        learnerId = UUID.randomUUID();

        CourseReferenceJpaEntity courseRef = courseReferenceRepository.save(
                CourseReferenceJpaEntity.builder()
                        .externalCourseId(UUID.randomUUID())
                        .titleCache("Streaming Course")
                        .slugCache("streaming-course")
                        .publishedCache(true)
                        .lastSyncedAt(Instant.now())
                        .build());

        ModuleJpaEntity module = moduleRepository.save(
                ModuleJpaEntity.builder()
                        .courseReference(courseRef)
                        .title("Module")
                        .displayOrder(0)
                        .build());

        publishedLesson = lessonRepository.save(
                LessonJpaEntity.builder()
                        .module(module)
                        .title("Video Lesson")
                        .lessonType(LessonType.VIDEO)
                        .displayOrder(0)
                        .workflowStatus(LessonWorkflowStatus.PUBLISHED)
                        .publishedAt(Instant.now())
                        .build());

        UUID videoId = UUID.randomUUID();
        readyVideo = videoRepository.save(
                VideoJpaEntity.builder()
                        .lessonId(publishedLesson.getId())
                        .originalS3Bucket("lms-bucket")
                        .originalS3Key("videos/" + videoId + "/original/v.mp4")
                        .hlsS3Prefix("videos/" + videoId + "/hls/")
                        .originalFilename("lecture.mp4")
                        .mimeType("video/mp4")
                        .fileSizeBytes(100_000_000L)
                        .status(VideoStatus.READY)
                        .build());
    }

    @AfterEach
    void tearDown() {
        watchProgressRepository.deleteAll();
        videoRepository.deleteAll();
        lessonRepository.deleteAll();
        moduleRepository.deleteAll();
        courseReferenceRepository.deleteAll();
    }

    // ── /manifest ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("200 manifest for enrolled learner with proxy master playlist URL")
    void manifest_enrolledLearner_returnsProxyUrl() throws Exception {
        mockMvc.perform(get("/api/v1/stream/lessons/" + publishedLesson.getId() + "/manifest")
                        .with(learnerJwt(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.masterPlaylistUrl")
                        .value(containsString("/api/v1/stream/lessons/" + publishedLesson.getId() + "/hls/master.m3u8")))
                .andExpect(jsonPath("$.videoId").value(readyVideo.getId().toString()))
                .andExpect(jsonPath("$.resumePositionSeconds").value(0.0));
    }

    @Test
    @DisplayName("200 manifest returns non-zero resume position when watch_progress exists")
    void manifest_returnsResumePosition() throws Exception {
        watchProgressRepository.save(
                WatchProgressJpaEntity.builder()
                        .learnerId(learnerId)
                        .lesson(publishedLesson)
                        .lastPositionSeconds(new BigDecimal("90.5"))
                        .percentageWatched(new BigDecimal("75.0"))
                        .updatedAt(Instant.now())
                        .build());

        mockMvc.perform(get("/api/v1/stream/lessons/" + publishedLesson.getId() + "/manifest")
                        .with(learnerJwt(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumePositionSeconds").value(90.5));
    }

    @Test
    @DisplayName("403 manifest for non-enrolled learner")
    void manifest_notEnrolled_returns403() throws Exception {
        // enrollmentCheckPort default is enrolled=true from AbstractIntegrationTest.
        // Override to return false
        given(enrollmentCheckPort.isEnrolled(any(UUID.class), any(UUID.class)))
                .willReturn(false);

        mockMvc.perform(get("/api/v1/stream/lessons/" + publishedLesson.getId() + "/manifest")
                        .with(learnerJwt(UUID.randomUUID())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("403 manifest for TRAINER role (streaming is LEARNER-only)")
    void manifest_trainerRole_returns403() throws Exception {
        mockMvc.perform(get("/api/v1/stream/lessons/" + publishedLesson.getId() + "/manifest")
                        .with(trainerJwt()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("404 manifest when video is not READY")
    void manifest_videoNotReady_returns404() throws Exception {
        readyVideo.setStatus(VideoStatus.PROCESSING);
        videoRepository.save(readyVideo);

        mockMvc.perform(get("/api/v1/stream/lessons/" + publishedLesson.getId() + "/manifest")
                        .with(learnerJwt(learnerId)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("401 manifest without JWT")
    void manifest_noJwt_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/stream/lessons/" + publishedLesson.getId() + "/manifest"))
                .andExpect(status().isUnauthorized());
    }

    // ── /hls/master.m3u8 proxy ────────────────────────────────────────────────

    @Test
    @DisplayName("200 HLS master.m3u8 with variant URLs rewritten to proxy")
    void hlsProxy_masterPlaylist_rewritesUrls() throws Exception {
        String masterContent = "#EXTM3U\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1280x720\n"
                + "0/playlist.m3u8\n"
                + "#EXT-X-STREAM-INF:BANDWIDTH=1500000,RESOLUTION=854x480\n"
                + "1/playlist.m3u8\n";

        given(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                .willReturn(ResponseBytes.fromByteArray(
                        GetObjectResponse.builder().build(),
                        masterContent.getBytes(StandardCharsets.UTF_8)));

        mockMvc.perform(get("/api/v1/stream/lessons/" + publishedLesson.getId() + "/hls/master.m3u8")
                        .with(learnerJwt(learnerId)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        containsString("application/vnd.apple.mpegurl")))
                // Variant URLs must point to our proxy, not raw S3
                .andExpect(content().string(
                        containsString("/api/v1/stream/lessons/" + publishedLesson.getId() + "/hls/0/playlist.m3u8")))
                .andExpect(content().string(
                        containsString("/api/v1/stream/lessons/" + publishedLesson.getId() + "/hls/1/playlist.m3u8")))
                // Directive lines must pass through
                .andExpect(content().string(containsString("#EXT-X-STREAM-INF")));
    }

    @Test
    @DisplayName("200 HLS variant playlist rewrites segment URLs")
    void hlsProxy_variantPlaylist_rewritesSegments() throws Exception {
        String variantContent = "#EXTM3U\n"
                + "#EXT-X-TARGETDURATION:10\n"
                + "#EXTINF:10.000000,\n"
                + "segment_000.ts\n"
                + "#EXTINF:10.000000,\n"
                + "segment_001.ts\n"
                + "#EXT-X-ENDLIST\n";

        given(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                .willReturn(ResponseBytes.fromByteArray(
                        GetObjectResponse.builder().build(),
                        variantContent.getBytes(StandardCharsets.UTF_8)));

        mockMvc.perform(get("/api/v1/stream/lessons/" + publishedLesson.getId() + "/hls/0/playlist.m3u8")
                        .with(learnerJwt(learnerId)))
                .andExpect(status().isOk())
                // Segment URLs must be resolved relative to "0/" directory
                .andExpect(content().string(
                        containsString("/api/v1/stream/lessons/" + publishedLesson.getId() + "/hls/0/segment_000.ts")))
                .andExpect(content().string(containsString("#EXT-X-ENDLIST")));
    }

    @Test
    @DisplayName("302 segment redirect to presigned S3 URL (never exposes raw S3 key)")
    void hlsProxy_segment_redirectsToPresignedUrl() throws Exception {
        // storagePort.generatePresignedGetUrl is mocked in AbstractIntegrationTest
        // to return "https://s3.example.com/test-presigned-url"

        mockMvc.perform(get("/api/v1/stream/lessons/" + publishedLesson.getId() + "/hls/0/segment_000.ts")
                        .with(learnerJwt(learnerId)))
                .andExpect(status().isFound())
                .andExpect(header().string("Location",
                        containsString("s3.example.com")));
    }

    @Test
    @DisplayName("error response follows platform envelope {error:{code,message,traceId}}")
    void hlsProxy_errorEnvelopeShape() throws Exception {
        mockMvc.perform(get("/api/v1/stream/lessons/" + UUID.randomUUID() + "/manifest")
                        .with(learnerJwt(learnerId)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.traceId").isString());
    }
}
