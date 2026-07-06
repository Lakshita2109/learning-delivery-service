package com.xebia.lms.learningdelivery.integration;

import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.*;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.*;
import com.xebia.lms.learningdelivery.interfaces.dto.request.ProgressPingRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for the progress tracking API.
 *
 * <p>Verifies the full progress ping → completion roll-up path through the REST layer.
 */
@DisplayName("Progress API — Integration")
class ProgressControllerIT extends AbstractIntegrationTest {

    @Autowired CourseReferenceJpaRepository courseReferenceRepository;
    @Autowired ModuleJpaRepository          moduleRepository;
    @Autowired LessonJpaRepository          lessonRepository;
    @Autowired WatchProgressJpaRepository   watchProgressRepository;
    @Autowired LessonCompletionJpaRepository lessonCompletionRepository;
    @Autowired ModuleCompletionJpaRepository moduleCompletionRepository;
    @Autowired CourseCompletionJpaRepository courseCompletionRepository;
    @Autowired OutboxJpaRepository          outboxRepository;

    private UUID learnerId;
    private CourseReferenceJpaEntity courseRef;
    private ModuleJpaEntity module;
    private LessonJpaEntity publishedLesson;

    @BeforeEach
    void seed() {
        learnerId = UUID.randomUUID();

        courseRef = courseReferenceRepository.save(
                CourseReferenceJpaEntity.builder()
                        .externalCourseId(UUID.randomUUID())
                        .titleCache("Progress Test Course")
                        .slugCache("progress-test-course")
                        .publishedCache(true)
                        .lastSyncedAt(Instant.now())
                        .build());

        module = moduleRepository.save(
                ModuleJpaEntity.builder()
                        .courseReference(courseRef)
                        .title("Module")
                        .displayOrder(0)
                        .build());

        publishedLesson = lessonRepository.save(
                LessonJpaEntity.builder()
                        .module(module)
                        .title("Published Lesson")
                        .lessonType(LessonType.DOCUMENT)
                        .displayOrder(0)
                        .workflowStatus(LessonWorkflowStatus.PUBLISHED)
                        .publishedAt(Instant.now())
                        .build());
    }

    @AfterEach
    void tearDown() {
        outboxRepository.deleteAll();
        courseCompletionRepository.deleteAll();
        moduleCompletionRepository.deleteAll();
        lessonCompletionRepository.deleteAll();
        watchProgressRepository.deleteAll();
        lessonRepository.deleteAll();
        moduleRepository.deleteAll();
        courseReferenceRepository.deleteAll();
    }

    @Test
    @DisplayName("POST /api/v1/lessons/{id}/progress creates watch_progress row")
    void ping_createsProgress() throws Exception {
        ProgressPingRequest request = new ProgressPingRequest(
                new BigDecimal("30.0"),
                new BigDecimal("120.0"),
                new BigDecimal("25.0"));

        mockMvc.perform(post("/api/v1/lessons/" + publishedLesson.getId() + "/progress")
                        .with(learnerJwt(learnerId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lessonId").value(publishedLesson.getId().toString()))
                .andExpect(jsonPath("$.percentageWatched").value(25.0))
                .andExpect(jsonPath("$.lastPositionSeconds").value(30.0))
                .andExpect(jsonPath("$.completed").value(false));

        // Verify DB row
        var progress = watchProgressRepository
                .findByLearnerIdAndLesson_Id(learnerId, publishedLesson.getId());
        assertThat(progress).isPresent();
        assertThat(progress.get().getPercentageWatched())
                .isEqualByComparingTo(new BigDecimal("25.0"));
    }

    @Test
    @DisplayName("ping at 90% threshold creates lesson_completion and outbox event")
    void ping_atThreshold_createsCompletion() throws Exception {
        ProgressPingRequest request = new ProgressPingRequest(
                new BigDecimal("108.0"),
                new BigDecimal("120.0"),
                new BigDecimal("90.0"));

        mockMvc.perform(post("/api/v1/lessons/" + publishedLesson.getId() + "/progress")
                        .with(learnerJwt(learnerId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));

        // lesson_completion row created
        assertThat(lessonCompletionRepository
                .existsByLearnerIdAndLessonId(learnerId, publishedLesson.getId())).isTrue();

        // Outbox event written
        assertThat(outboxRepository.count()).isGreaterThanOrEqualTo(1L);

        // Module and course completions cascade (1 lesson = full module = full course)
        assertThat(moduleCompletionRepository
                .existsByLearnerIdAndModuleId(learnerId, module.getId())).isTrue();
        assertThat(courseCompletionRepository
                .existsByLearnerIdAndCourseReferenceId(learnerId, courseRef.getId())).isTrue();
    }

    @Test
    @DisplayName("repeated pings above threshold do not create duplicate lesson_completion")
    void ping_noDuplicateCompletion() throws Exception {
        ProgressPingRequest request = new ProgressPingRequest(
                new BigDecimal("108.0"),
                new BigDecimal("120.0"),
                new BigDecimal("95.0"));

        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/v1/lessons/" + publishedLesson.getId() + "/progress")
                            .with(learnerJwt(learnerId))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .header("Idempotency-Key", UUID.randomUUID().toString()))
                    .andExpect(status().isOk());
        }

        long completionCount = lessonCompletionRepository.findByLearnerId(learnerId).stream()
                .filter(c -> c.getLessonId().equals(publishedLesson.getId()))
                .count();
        assertThat(completionCount).isEqualTo(1L);
    }

    @Test
    @DisplayName("403 when ADMIN tries to submit a progress ping (only LEARNER allowed)")
    void ping_forbiddenForAdmin() throws Exception {
        ProgressPingRequest request = new ProgressPingRequest(
                BigDecimal.TEN, null, BigDecimal.TEN);

        mockMvc.perform(post("/api/v1/lessons/" + publishedLesson.getId() + "/progress")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET /api/v1/courses/{courseRefId}/progress returns summary for learner")
    void summary_returnsCourseProgress() throws Exception {
        // Seed some progress
        ProgressPingRequest request = new ProgressPingRequest(
                new BigDecimal("50.0"),
                new BigDecimal("120.0"),
                new BigDecimal("40.0"));

        mockMvc.perform(post("/api/v1/lessons/" + publishedLesson.getId() + "/progress")
                        .with(learnerJwt(learnerId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/courses/" + courseRef.getId() + "/progress")
                        .with(learnerJwt(learnerId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.learnerId").value(learnerId.toString()))
                .andExpect(jsonPath("$.courseReferenceId").value(courseRef.getId().toString()))
                .andExpect(jsonPath("$.courseStatus").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.lessonProgresses").isArray());
    }
}
