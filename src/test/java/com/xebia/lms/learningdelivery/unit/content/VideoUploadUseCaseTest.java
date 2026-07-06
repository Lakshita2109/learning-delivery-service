package com.xebia.lms.learningdelivery.unit.content;

import com.xebia.lms.learningdelivery.application.port.StoragePort;
import com.xebia.lms.learningdelivery.application.video.VideoUploadUseCase;
import com.xebia.lms.learningdelivery.config.properties.VideoProperties;
import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.domain.video.VideoStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ConversionJobJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseReferenceJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ModuleJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.VideoJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.ConversionJobJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.VideoJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.VideoUploadInitRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.VideoUploadInitResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ConflictException;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.mapper.VideoMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

/**
 * Unit tests for {@link VideoUploadUseCase}.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("VideoUploadUseCase")
class VideoUploadUseCaseTest {

    @Mock VideoJpaRepository       videoRepository;
    @Mock ConversionJobJpaRepository conversionJobRepository;
    @Mock LessonJpaRepository      lessonRepository;
    @Mock StoragePort              storagePort;
    @Mock VideoMapper              videoMapper;
    @Mock VideoProperties          videoProperties;

    @InjectMocks VideoUploadUseCase useCase;

    private UUID lessonId;
    private UUID videoId;
    private LessonJpaEntity lesson;
    private VideoJpaEntity  video;
    private AuthenticatedPrincipal trainerPrincipal;
    private AuthenticatedPrincipal learnerPrincipal;

    @BeforeEach
    void setUp() {
        lessonId = UUID.randomUUID();
        videoId  = UUID.randomUUID();

        ReflectionTestUtils.setField(useCase, "bucket", "test-bucket");

        CourseReferenceJpaEntity courseRef = CourseReferenceJpaEntity.builder()
                .id(UUID.randomUUID()).externalCourseId(UUID.randomUUID())
                .titleCache("Course").slugCache("course")
                .publishedCache(true).lastSyncedAt(Instant.now()).build();

        ModuleJpaEntity module = ModuleJpaEntity.builder()
                .id(UUID.randomUUID()).courseReference(courseRef)
                .title("M").displayOrder(0).build();

        lesson = LessonJpaEntity.builder()
                .id(lessonId).module(module).title("L")
                .lessonType(LessonType.VIDEO).displayOrder(0)
                .workflowStatus(LessonWorkflowStatus.DRAFT).build();

        video = VideoJpaEntity.builder()
                .id(videoId).lessonId(lessonId)
                .originalS3Bucket("test-bucket").originalS3Key("videos/x/original/v.mp4")
                .originalFilename("lecture.mp4").mimeType("video/mp4")
                .fileSizeBytes(1_000_000L).status(VideoStatus.PENDING).build();

        trainerPrincipal = new AuthenticatedPrincipal(UUID.randomUUID(), "TRAINER", 1);
        learnerPrincipal = new AuthenticatedPrincipal(UUID.randomUUID(), "LEARNER", 1);

        // Default stubs for VideoProperties
        var videoConfig = mock(VideoProperties.VideoConfig.class);
        given(videoProperties.video()).willReturn(videoConfig);
        given(videoConfig.allowedMimeTypes()).willReturn(List.of("video/mp4", "video/quicktime"));
        given(videoConfig.maxFileSizeBytes()).willReturn(5_000_000_000L);
    }

    @Nested
    @DisplayName("initiateUpload()")
    class InitiateUpload {

        @Test
        @DisplayName("creates PENDING video and returns presigned PUT URL")
        void initiate_success() {
            VideoUploadInitRequest req = new VideoUploadInitRequest(
                    lessonId, "lecture.mp4", "video/mp4", 1_000_000L);

            given(lessonRepository.findActiveById(lessonId)).willReturn(Optional.of(lesson));
            given(videoRepository.existsByLessonIdAndStatusNot(lessonId, VideoStatus.FAILED))
                    .willReturn(false);
            given(videoRepository.save(any(VideoJpaEntity.class))).willReturn(video);
            given(storagePort.generatePresignedPutUrl(anyString(), anyString(), anyString(), any()))
                    .willReturn("https://s3.example.com/presigned-put");

            VideoUploadInitResponse response = useCase.initiateUpload(req, trainerPrincipal);

            assertThat(response.uploadUrl()).isEqualTo("https://s3.example.com/presigned-put");
            assertThat(response.videoId()).isEqualTo(videoId);
            assertThat(response.uploadUrlExpiresAt()).isAfter(Instant.now());

            ArgumentCaptor<VideoJpaEntity> captor = ArgumentCaptor.forClass(VideoJpaEntity.class);
            then(videoRepository).should().save(captor.capture());
            assertThat(captor.getValue().getStatus()).isEqualTo(VideoStatus.PENDING);
        }

        @Test
        @DisplayName("throws ConflictException when lesson already has an active video")
        void initiate_duplicateVideo() {
            VideoUploadInitRequest req = new VideoUploadInitRequest(
                    lessonId, "v.mp4", "video/mp4", 1_000_000L);

            given(lessonRepository.findActiveById(lessonId)).willReturn(Optional.of(lesson));
            given(videoRepository.existsByLessonIdAndStatusNot(lessonId, VideoStatus.FAILED))
                    .willReturn(true);

            assertThatThrownBy(() -> useCase.initiateUpload(req, trainerPrincipal))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("already has an active video");
        }

        @Test
        @DisplayName("throws ConflictException for unsupported MIME type")
        void initiate_unsupportedMime() {
            VideoUploadInitRequest req = new VideoUploadInitRequest(
                    lessonId, "hack.exe", "application/octet-stream", 1_000_000L);

            assertThatThrownBy(() -> useCase.initiateUpload(req, trainerPrincipal))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("Unsupported MIME type");
        }

        @Test
        @DisplayName("throws ForbiddenException for LEARNER role")
        void initiate_forbidden() {
            VideoUploadInitRequest req = new VideoUploadInitRequest(
                    lessonId, "v.mp4", "video/mp4", 1_000_000L);

            assertThatThrownBy(() -> useCase.initiateUpload(req, learnerPrincipal))
                    .isInstanceOf(ForbiddenException.class);

            then(videoRepository).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("throws ConflictException when file exceeds max size")
        void initiate_fileTooLarge() {
            VideoUploadInitRequest req = new VideoUploadInitRequest(
                    lessonId, "v.mp4", "video/mp4", 6_000_000_000L);

            assertThatThrownBy(() -> useCase.initiateUpload(req, trainerPrincipal))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("exceeds maximum");
        }
    }
}
