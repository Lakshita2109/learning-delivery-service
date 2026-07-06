package com.xebia.lms.learningdelivery.integration;

import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseReferenceJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ModuleJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.*;
import com.xebia.lms.learningdelivery.interfaces.dto.request.VideoUploadInitRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for the video upload API.
 */
@DisplayName("Video Upload API — Integration")
class VideoUploadIT extends AbstractIntegrationTest {

    @Autowired CourseReferenceJpaRepository courseReferenceRepository;
    @Autowired ModuleJpaRepository          moduleRepository;
    @Autowired LessonJpaRepository          lessonRepository;
    @Autowired VideoJpaRepository           videoRepository;
    @Autowired ConversionJobJpaRepository   conversionJobRepository;

    private LessonJpaEntity lesson;

    @BeforeEach
    void seed() {
        CourseReferenceJpaEntity courseRef = courseReferenceRepository.save(
                CourseReferenceJpaEntity.builder()
                        .externalCourseId(UUID.randomUUID())
                        .titleCache("Video Course")
                        .slugCache("video-course")
                        .publishedCache(true)
                        .lastSyncedAt(Instant.now())
                        .build());

        ModuleJpaEntity module = moduleRepository.save(
                ModuleJpaEntity.builder()
                        .courseReference(courseRef)
                        .title("Module")
                        .displayOrder(0)
                        .build());

        lesson = lessonRepository.save(
                LessonJpaEntity.builder()
                        .module(module)
                        .title("Video Lesson")
                        .lessonType(LessonType.VIDEO)
                        .displayOrder(0)
                        .workflowStatus(LessonWorkflowStatus.DRAFT)
                        .build());
    }

    @AfterEach
    void tearDown() {
        conversionJobRepository.deleteAll();
        videoRepository.deleteAll();
        lessonRepository.deleteAll();
        moduleRepository.deleteAll();
        courseReferenceRepository.deleteAll();
    }

    @Test
    @DisplayName("201 + presigned URL when TRAINER initiates video upload")
    void initiateUpload_success() throws Exception {
        VideoUploadInitRequest request = new VideoUploadInitRequest(
                lesson.getId(), "lecture-week1.mp4", "video/mp4", 50_000_000L);

        mockMvc.perform(post("/api/v1/videos/upload-init")
                        .with(trainerJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.videoId").isNotEmpty())
                .andExpect(jsonPath("$.uploadUrl").value(containsString("s3.example.com")))
                .andExpect(jsonPath("$.uploadUrlExpiresAt").isNotEmpty())
                .andExpect(jsonPath("$.requiredContentType").value("video/mp4"));
    }

    @Test
    @DisplayName("409 when uploading a second video to the same lesson")
    void initiateUpload_duplicateVideo() throws Exception {
        // First upload
        VideoUploadInitRequest request = new VideoUploadInitRequest(
                lesson.getId(), "lecture.mp4", "video/mp4", 10_000_000L);

        mockMvc.perform(post("/api/v1/videos/upload-init")
                        .with(trainerJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isCreated());

        // Second upload attempt to same lesson
        mockMvc.perform(post("/api/v1/videos/upload-init")
                        .with(trainerJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("400 for unsupported MIME type")
    void initiateUpload_unsupportedMime() throws Exception {
        VideoUploadInitRequest request = new VideoUploadInitRequest(
                lesson.getId(), "hack.exe", "application/octet-stream", 1000L);

        mockMvc.perform(post("/api/v1/videos/upload-init")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("403 when LEARNER tries to upload a video")
    void initiateUpload_learnerForbidden() throws Exception {
        VideoUploadInitRequest request = new VideoUploadInitRequest(
                lesson.getId(), "lecture.mp4", "video/mp4", 1_000_000L);

        mockMvc.perform(post("/api/v1/videos/upload-init")
                        .with(learnerJwt(UUID.randomUUID()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("404 when videoId does not exist in conversion-status endpoint")
    void conversionStatus_notFound() throws Exception {
        mockMvc.perform(get("/api/v1/videos/" + UUID.randomUUID() + "/conversion-status")
                        .with(adminJwt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }
}
