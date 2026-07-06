package com.xebia.lms.learningdelivery.unit.content;

import com.xebia.lms.learningdelivery.application.port.EnrollmentCheckPort;
import com.xebia.lms.learningdelivery.application.port.StoragePort;
import com.xebia.lms.learningdelivery.application.video.StreamingUseCase;
import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.domain.video.VideoStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.*;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.*;
import com.xebia.lms.learningdelivery.interfaces.dto.response.StreamingManifestResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

/**
 * Unit tests for {@link StreamingUseCase}.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("StreamingUseCase")
class StreamingUseCaseTest {

    @Mock LessonJpaRepository        lessonRepository;
    @Mock VideoJpaRepository         videoRepository;
    @Mock WatchProgressJpaRepository watchProgressRepository;
    @Mock EnrollmentCheckPort        enrollmentCheckPort;
    @Mock StoragePort                storagePort;
    @Mock S3Client                   s3Client;

    @InjectMocks StreamingUseCase useCase;

    private UUID                   learnerId;
    private UUID                   lessonId;
    private UUID                   videoId;
    private UUID                   externalCourseId;
    private LessonJpaEntity        publishedLesson;
    private VideoJpaEntity         readyVideo;
    private AuthenticatedPrincipal learnerPrincipal;
    private AuthenticatedPrincipal adminPrincipal;
    private static final String    BASE_URL = "https://api.lms.xebia.com";

    @BeforeEach
    void setUp() {
        learnerId        = UUID.randomUUID();
        lessonId         = UUID.randomUUID();
        videoId          = UUID.randomUUID();
        externalCourseId = UUID.randomUUID();

        ReflectionTestUtils.setField(useCase, "bucket", "lms-bucket");

        learnerPrincipal = new AuthenticatedPrincipal(learnerId,          "LEARNER", 1);
        adminPrincipal   = new AuthenticatedPrincipal(UUID.randomUUID(), "ADMIN",   1);

        CourseReferenceJpaEntity courseRef = CourseReferenceJpaEntity.builder()
                .id(UUID.randomUUID()).externalCourseId(externalCourseId)
                .titleCache("C").slugCache("c").publishedCache(true)
                .lastSyncedAt(Instant.now()).build();

        ModuleJpaEntity module = ModuleJpaEntity.builder()
                .id(UUID.randomUUID()).courseReference(courseRef)
                .title("M").displayOrder(0).build();

        publishedLesson = LessonJpaEntity.builder()
                .id(lessonId).module(module).title("L")
                .lessonType(LessonType.VIDEO).displayOrder(0)
                .workflowStatus(LessonWorkflowStatus.PUBLISHED)
                .publishedAt(Instant.now()).build();

        readyVideo = VideoJpaEntity.builder()
                .id(videoId).lessonId(lessonId)
                .originalS3Bucket("lms-bucket")
                .originalS3Key("videos/" + videoId + "/original/v.mp4")
                .hlsS3Prefix("videos/" + videoId + "/hls/")
                .originalFilename("lecture.mp4").mimeType("video/mp4")
                .fileSizeBytes(50_000_000L).status(VideoStatus.READY).build();
    }

    // ── getManifest() ─────────────────────────────────────────────────────────

    @Nested
    @DisplayName("getManifest()")
    class GetManifest {

        @BeforeEach
        void commonStubs() {
            given(lessonRepository.findActiveById(lessonId))
                    .willReturn(Optional.of(publishedLesson));
            given(enrollmentCheckPort.isEnrolled(learnerId, externalCourseId))
                    .willReturn(true);
            given(videoRepository.findReadyByLessonId(lessonId))
                    .willReturn(Optional.of(readyVideo));
            given(watchProgressRepository.findByLearnerIdAndLesson_Id(learnerId, lessonId))
                    .willReturn(Optional.empty());
        }

        @Test
        @DisplayName("returns manifest with proxy master playlist URL")
        void manifest_returnsProxyUrl() {
            StreamingManifestResponse result =
                    useCase.getManifest(lessonId, learnerPrincipal, BASE_URL);

            assertThat(result.masterPlaylistUrl())
                    .isEqualTo(BASE_URL + "/api/v1/stream/lessons/" + lessonId + "/hls/master.m3u8");
            assertThat(result.videoId()).isEqualTo(videoId);
            assertThat(result.lessonId()).isEqualTo(lessonId);
        }

        @Test
        @DisplayName("returns resume position from watch_progress when available")
        void manifest_returnsResumePosition() {
            WatchProgressJpaEntity progress = WatchProgressJpaEntity.builder()
                    .learnerId(learnerId).lesson(publishedLesson)
                    .lastPositionSeconds(new BigDecimal("135.5"))
                    .percentageWatched(new BigDecimal("42.0"))
                    .updatedAt(Instant.now()).build();
            given(watchProgressRepository.findByLearnerIdAndLesson_Id(learnerId, lessonId))
                    .willReturn(Optional.of(progress));

            StreamingManifestResponse result =
                    useCase.getManifest(lessonId, learnerPrincipal, BASE_URL);

            assertThat(result.resumePositionSeconds()).isEqualTo(135.5);
        }

        @Test
        @DisplayName("returns 0.0 resume position when no watch_progress exists")
        void manifest_zeroResumePosition_whenNoProgress() {
            StreamingManifestResponse result =
                    useCase.getManifest(lessonId, learnerPrincipal, BASE_URL);

            assertThat(result.resumePositionSeconds()).isEqualTo(0.0);
        }

        @Test
        @DisplayName("throws ForbiddenException when caller is not LEARNER")
        void manifest_forbiddenForAdmin() {
            assertThatThrownBy(() ->
                    useCase.getManifest(lessonId, adminPrincipal, BASE_URL))
                    .isInstanceOf(ForbiddenException.class);
            then(lessonRepository).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("throws ForbiddenException when learner is not enrolled")
        void manifest_notEnrolled() {
            given(enrollmentCheckPort.isEnrolled(learnerId, externalCourseId))
                    .willReturn(false);

            assertThatThrownBy(() ->
                    useCase.getManifest(lessonId, learnerPrincipal, BASE_URL))
                    .isInstanceOf(ForbiddenException.class)
                    .hasMessageContaining("enrolled");
        }

        @Test
        @DisplayName("throws ResourceNotFoundException when video is not READY")
        void manifest_videoNotReady() {
            given(videoRepository.findReadyByLessonId(lessonId))
                    .willReturn(Optional.empty());

            assertThatThrownBy(() ->
                    useCase.getManifest(lessonId, learnerPrincipal, BASE_URL))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("throws ResourceNotFoundException for non-published lesson")
        void manifest_lessonNotPublished() {
            publishedLesson.setWorkflowStatus(LessonWorkflowStatus.DRAFT);

            assertThatThrownBy(() ->
                    useCase.getManifest(lessonId, learnerPrincipal, BASE_URL))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // ── servePlaylist() ───────────────────────────────────────────────────────

    @Nested
    @DisplayName("servePlaylist()")
    class ServePlaylist {

        @BeforeEach
        void commonStubs() {
            given(lessonRepository.findActiveById(lessonId))
                    .willReturn(Optional.of(publishedLesson));
            given(enrollmentCheckPort.isEnrolled(learnerId, externalCourseId))
                    .willReturn(true);
            given(videoRepository.findReadyByLessonId(lessonId))
                    .willReturn(Optional.of(readyVideo));
        }

        @Test
        @DisplayName("rewrites variant playlist URLs to proxy endpoints in master.m3u8")
        void servePlaylist_rewritesMasterVariantUrls() {
            String masterContent = """
                    #EXTM3U
                    #EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1280x720
                    0/playlist.m3u8
                    #EXT-X-STREAM-INF:BANDWIDTH=1500000,RESOLUTION=854x480
                    1/playlist.m3u8
                    #EXT-X-STREAM-INF:BANDWIDTH=750000,RESOLUTION=640x360
                    2/playlist.m3u8
                    """;

            ResponseBytes<GetObjectResponse> responseBytes =
                    ResponseBytes.fromByteArray(
                            GetObjectResponse.builder().build(),
                            masterContent.getBytes(StandardCharsets.UTF_8));
            given(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                    .willReturn(responseBytes);

            String result = useCase.servePlaylist(
                    lessonId, "master.m3u8", learnerPrincipal, BASE_URL);

            String proxyBase = BASE_URL + "/api/v1/stream/lessons/" + lessonId + "/hls/";
            assertThat(result).contains(proxyBase + "0/playlist.m3u8");
            assertThat(result).contains(proxyBase + "1/playlist.m3u8");
            assertThat(result).contains(proxyBase + "2/playlist.m3u8");
            assertThat(result).contains("#EXT-X-STREAM-INF:BANDWIDTH=3000000");
        }

        @Test
        @DisplayName("rewrites segment URLs relative to variant directory in 0/playlist.m3u8")
        void servePlaylist_rewritesSegmentUrlsWithDirectory() {
            String variantContent = """
                    #EXTM3U
                    #EXT-X-TARGETDURATION:10
                    #EXT-X-VERSION:3
                    #EXTINF:10.000000,
                    segment_000.ts
                    #EXTINF:10.000000,
                    segment_001.ts
                    #EXT-X-ENDLIST
                    """;

            ResponseBytes<GetObjectResponse> responseBytes =
                    ResponseBytes.fromByteArray(
                            GetObjectResponse.builder().build(),
                            variantContent.getBytes(StandardCharsets.UTF_8));
            given(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                    .willReturn(responseBytes);

            // Current path is "0/playlist.m3u8" — so segments should resolve to "0/segment_*.ts"
            String result = useCase.servePlaylist(
                    lessonId, "0/playlist.m3u8", learnerPrincipal, BASE_URL);

            String proxyBase = BASE_URL + "/api/v1/stream/lessons/" + lessonId + "/hls/";
            assertThat(result).contains(proxyBase + "0/segment_000.ts");
            assertThat(result).contains(proxyBase + "0/segment_001.ts");
            // HLS directives must not be modified
            assertThat(result).contains("#EXTINF:10.000000,");
            assertThat(result).contains("#EXT-X-ENDLIST");
        }

        @Test
        @DisplayName("passes HLS directive lines (#) through unchanged")
        void servePlaylist_passesDirectiveLinesUnchanged() {
            String content = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-ENDLIST\n";
            ResponseBytes<GetObjectResponse> responseBytes =
                    ResponseBytes.fromByteArray(
                            GetObjectResponse.builder().build(),
                            content.getBytes(StandardCharsets.UTF_8));
            given(s3Client.getObjectAsBytes(any(GetObjectRequest.class)))
                    .willReturn(responseBytes);

            String result = useCase.servePlaylist(
                    lessonId, "master.m3u8", learnerPrincipal, BASE_URL);

            assertThat(result).contains("#EXTM3U");
            assertThat(result).contains("#EXT-X-VERSION:3");
            assertThat(result).contains("#EXT-X-ENDLIST");
        }
    }

    // ── generateSegmentUrl() ─────────────────────────────────────────────────

    @Nested
    @DisplayName("generateSegmentUrl()")
    class GenerateSegmentUrl {

        @Test
        @DisplayName("returns presigned URL for segment after enrollment validation")
        void segmentUrl_returnsPresignedUrl() {
            given(lessonRepository.findActiveById(lessonId))
                    .willReturn(Optional.of(publishedLesson));
            given(enrollmentCheckPort.isEnrolled(learnerId, externalCourseId))
                    .willReturn(true);
            given(videoRepository.findReadyByLessonId(lessonId))
                    .willReturn(Optional.of(readyVideo));
            given(storagePort.generatePresignedGetUrl(
                    eq("lms-bucket"),
                    eq("videos/" + videoId + "/hls/0/segment_000.ts"),
                    any(Duration.class)))
                    .willReturn("https://s3.example.com/presigned-segment");

            String url = useCase.generateSegmentUrl(
                    lessonId, "0/segment_000.ts", learnerPrincipal);

            assertThat(url).isEqualTo("https://s3.example.com/presigned-segment");
        }

        @Test
        @DisplayName("throws ForbiddenException when not enrolled")
        void segmentUrl_notEnrolled() {
            given(lessonRepository.findActiveById(lessonId))
                    .willReturn(Optional.of(publishedLesson));
            given(enrollmentCheckPort.isEnrolled(learnerId, externalCourseId))
                    .willReturn(false);

            assertThatThrownBy(() ->
                    useCase.generateSegmentUrl(lessonId, "0/segment_000.ts", learnerPrincipal))
                    .isInstanceOf(ForbiddenException.class);

            then(storagePort).shouldHaveNoInteractions();
        }
    }
}
