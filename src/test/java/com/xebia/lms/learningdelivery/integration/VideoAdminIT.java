package com.xebia.lms.learningdelivery.integration;

import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.domain.video.ConversionJobStatus;
import com.xebia.lms.learningdelivery.domain.video.VideoStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.*;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for video admin operations:
 * re-trigger conversion, by-lesson lookup, and outbox replay.
 */
@DisplayName("Video Admin API — Integration")
class VideoAdminIT extends AbstractIntegrationTest {

    @Autowired CourseReferenceJpaRepository courseReferenceRepository;
    @Autowired ModuleJpaRepository          moduleRepository;
    @Autowired LessonJpaRepository          lessonRepository;
    @Autowired VideoJpaRepository           videoRepository;
    @Autowired ConversionJobJpaRepository   conversionJobRepository;
    @Autowired OutboxJpaRepository          outboxRepository;
    @Autowired AuditLogJpaRepository        auditLogRepository;

    private LessonJpaEntity lesson;

    @BeforeEach
    void seed() {
        CourseReferenceJpaEntity courseRef = courseReferenceRepository.save(
                CourseReferenceJpaEntity.builder()
                        .externalCourseId(UUID.randomUUID())
                        .titleCache("Admin Course")
                        .slugCache("admin-course")
                        .publishedCache(true)
                        .lastSyncedAt(Instant.now())
                        .build());

        ModuleJpaEntity module = moduleRepository.save(
                ModuleJpaEntity.builder()
                        .courseReference(courseRef).title("M").displayOrder(0).build());

        lesson = lessonRepository.save(
                LessonJpaEntity.builder()
                        .module(module).title("L")
                        .lessonType(LessonType.VIDEO).displayOrder(0)
                        .workflowStatus(LessonWorkflowStatus.DRAFT).build());
    }

    @AfterEach
    void tearDown() {
        auditLogRepository.deleteAll();
        outboxRepository.deleteAll();
        conversionJobRepository.deleteAll();
        videoRepository.deleteAll();
        lessonRepository.deleteAll();
        moduleRepository.deleteAll();
        courseReferenceRepository.deleteAll();
    }

    // ── GET /videos/by-lesson/{lessonId} ─────────────────────────────────────

    @Test
    @DisplayName("GET /videos/by-lesson/{lessonId} returns video for existing lesson")
    void getByLesson_success() throws Exception {
        VideoJpaEntity video = videoRepository.save(
                VideoJpaEntity.builder()
                        .lessonId(lesson.getId())
                        .originalS3Bucket("test-bucket")
                        .originalS3Key("videos/x/original/v.mp4")
                        .hlsS3Prefix("videos/x/hls/")
                        .originalFilename("lecture.mp4")
                        .mimeType("video/mp4")
                        .fileSizeBytes(50_000_000L)
                        .status(VideoStatus.READY)
                        .build());

        mockMvc.perform(get("/api/v1/videos/by-lesson/" + lesson.getId())
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(video.getId().toString()))
                .andExpect(jsonPath("$.lessonId").value(lesson.getId().toString()))
                .andExpect(jsonPath("$.status").value("READY"))
                // CRITICAL: raw S3 key must NOT be in any response field
                .andExpect(jsonPath("$.s3Key").doesNotExist())
                .andExpect(jsonPath("$.originalS3Key").doesNotExist())
                .andExpect(jsonPath("$.hlsS3Prefix").doesNotExist());
    }

    @Test
    @DisplayName("GET /videos/by-lesson/{lessonId} returns 404 when no video exists")
    void getByLesson_notFound() throws Exception {
        mockMvc.perform(get("/api/v1/videos/by-lesson/" + UUID.randomUUID())
                        .with(adminJwt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }

    // ── POST /videos/{videoId}/retrigger-conversion ──────────────────────────

    @Test
    @DisplayName("retrigger-conversion creates new QUEUED job for FAILED video")
    void retrigger_success() throws Exception {
        // Seed a FAILED video with an original S3 file
        VideoJpaEntity failedVideo = videoRepository.save(
                VideoJpaEntity.builder()
                        .lessonId(lesson.getId())
                        .originalS3Bucket("test-bucket")
                        .originalS3Key("videos/x/original/v.mp4")
                        .hlsS3Prefix("videos/x/hls/")
                        .originalFilename("lecture.mp4")
                        .mimeType("video/mp4")
                        .fileSizeBytes(50_000_000L)
                        .status(VideoStatus.FAILED)
                        .build());

        // storagePort.objectExists returns true from AbstractIntegrationTest mocks
        mockMvc.perform(post("/api/v1/videos/" + failedVideo.getId() + "/retrigger-conversion")
                        .with(adminJwt())
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("PROCESSING"));

        // Verify a QUEUED conversion job was created
        assertThat(conversionJobRepository.findByVideo_Id(failedVideo.getId())).isPresent();
        assertThat(conversionJobRepository.findByVideo_Id(failedVideo.getId()).get().getStatus())
                .isEqualTo(ConversionJobStatus.QUEUED);
    }

    @Test
    @DisplayName("retrigger-conversion returns 409 when video is not FAILED")
    void retrigger_notFailed_conflict() throws Exception {
        VideoJpaEntity readyVideo = videoRepository.save(
                VideoJpaEntity.builder()
                        .lessonId(lesson.getId())
                        .originalS3Bucket("test-bucket")
                        .originalS3Key("videos/x/original/v.mp4")
                        .hlsS3Prefix("videos/x/hls/")
                        .originalFilename("lecture.mp4")
                        .mimeType("video/mp4")
                        .fileSizeBytes(50_000_000L)
                        .status(VideoStatus.READY)
                        .build());

        mockMvc.perform(post("/api/v1/videos/" + readyVideo.getId() + "/retrigger-conversion")
                        .with(adminJwt())
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("retrigger-conversion returns 403 for TRAINER role")
    void retrigger_forbiddenForTrainer() throws Exception {
        VideoJpaEntity video = videoRepository.save(
                VideoJpaEntity.builder()
                        .lessonId(lesson.getId())
                        .originalS3Bucket("test-bucket")
                        .originalS3Key("videos/x/original/v.mp4")
                        .originalFilename("v.mp4").mimeType("video/mp4")
                        .fileSizeBytes(1L).status(VideoStatus.FAILED).build());

        mockMvc.perform(post("/api/v1/videos/" + video.getId() + "/retrigger-conversion")
                        .with(trainerJwt())
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden());
    }

    // ── POST /admin/outbox/{outboxId}/replay ─────────────────────────────────

    @Test
    @DisplayName("outbox replay resets DEAD entry to PENDING")
    void outboxReplay_success() throws Exception {
        OutboxJpaEntity dead = outboxRepository.save(
                OutboxJpaEntity.builder()
                        .aggregateType("LESSON")
                        .aggregateId(lesson.getId())
                        .eventType("LessonPublishedEvent")
                        .payload("{\"lessonId\":\"" + lesson.getId() + "\"}")
                        .idempotencyKey(UUID.randomUUID().toString())
                        .status(com.xebia.lms.learningdelivery.domain.shared.OutboxStatus.DEAD)
                        .attempts(5)
                        .createdAt(Instant.now())
                        .updatedAt(Instant.now())
                        .build());

        mockMvc.perform(post("/api/v1/admin/outbox/" + dead.getOutboxId() + "/replay")
                        .with(adminJwt()))
                .andExpect(status().isNoContent());

        OutboxJpaEntity updated = outboxRepository.findById(dead.getOutboxId()).orElseThrow();
        assertThat(updated.getStatus())
                .isEqualTo(com.xebia.lms.learningdelivery.domain.shared.OutboxStatus.PENDING);
        assertThat(updated.getAttempts()).isEqualTo(0);
    }

    @Test
    @DisplayName("outbox replay returns 403 for non-ADMIN")
    void outboxReplay_forbiddenForLearner() throws Exception {
        mockMvc.perform(post("/api/v1/admin/outbox/" + UUID.randomUUID() + "/replay")
                        .with(learnerJwt(UUID.randomUUID())))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("outbox status summary returns counts by status")
    void outboxSummary_success() throws Exception {
        mockMvc.perform(get("/api/v1/admin/outbox/summary")
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.PENDING").isNumber())
                .andExpect(jsonPath("$.DEAD").isNumber())
                .andExpect(jsonPath("$.FAILED").isNumber())
                .andExpect(jsonPath("$.SENT").isNumber());
    }
}
