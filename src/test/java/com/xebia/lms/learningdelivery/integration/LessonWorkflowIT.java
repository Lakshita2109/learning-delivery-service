package com.xebia.lms.learningdelivery.integration;

import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseReferenceJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ModuleJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.*;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateLessonRequest;
import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.interfaces.dto.request.LessonWorkflowRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for the lesson publication workflow API.
 *
 * <p>Tests the full DRAFT → IN_REVIEW → PUBLISHED state machine through the REST layer,
 * verifying that:
 * <ul>
 *   <li>Workflow transitions are correctly persisted.</li>
 *   <li>Forbidden transitions return 422 with the SDD error envelope.</li>
 *   <li>Only ADMIN can approve/reject; TRAINER can only submit.</li>
 *   <li>Scheduled publish sets the correct status and timestamp.</li>
 * </ul>
 */
@DisplayName("Lesson Workflow API — Integration")
class LessonWorkflowIT extends AbstractIntegrationTest {

    @Autowired CourseReferenceJpaRepository courseReferenceRepository;
    @Autowired ModuleJpaRepository          moduleRepository;
    @Autowired LessonJpaRepository          lessonRepository;
    @Autowired OutboxJpaRepository          outboxRepository;
    @Autowired AuditLogJpaRepository        auditLogRepository;

    private CourseReferenceJpaEntity courseRef;
    private ModuleJpaEntity          module;

    @BeforeEach
    void seed() {
        courseRef = courseReferenceRepository.save(
                CourseReferenceJpaEntity.builder()
                        .externalCourseId(UUID.randomUUID())
                        .titleCache("Workflow Course")
                        .slugCache("workflow-course")
                        .publishedCache(true)
                        .lastSyncedAt(Instant.now())
                        .build());

        module = moduleRepository.save(
                ModuleJpaEntity.builder()
                        .courseReference(courseRef)
                        .title("Module")
                        .displayOrder(0)
                        .build());
    }

    @AfterEach
    void tearDown() {
        outboxRepository.deleteAll();
        auditLogRepository.deleteAll();
        lessonRepository.deleteAll();
        moduleRepository.deleteAll();
        courseReferenceRepository.deleteAll();
    }

    @Test
    @DisplayName("Full happy path: DRAFT → IN_REVIEW → PUBLISHED → UNPUBLISHED → PUBLISHED")
    void fullWorkflow_happyPath() throws Exception {
        // 1. Create a DRAFT lesson
        String lessonId = createLesson("Full Workflow Lesson");

        assertWorkflowStatus(lessonId, "DRAFT");

        // 2. TRAINER submits for review
        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/submit")
                        .with(trainerJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowStatus").value("IN_REVIEW"));

        // 3. ADMIN approves (immediate publish)
        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/approve")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowStatus").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").isNotEmpty());

        // 4. Verify outbox event was written
        long outboxCount = outboxRepository.count();
        assertThat(outboxCount).isGreaterThanOrEqualTo(1L);

        // 5. ADMIN unpublishes
        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/unpublish")
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowStatus").value("UNPUBLISHED"));

        // 6. ADMIN republishes
        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/republish")
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowStatus").value("PUBLISHED"));
    }

    @Test
    @DisplayName("DRAFT → IN_REVIEW → REJECTED → IN_REVIEW (resubmit)")
    void rejectAndResubmit() throws Exception {
        String lessonId = createLesson("Rejected Lesson");

        // Submit
        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/submit")
                        .with(adminJwt()))
                .andExpect(status().isOk());

        // Reject with a comment
        LessonWorkflowRequest rejectReq = new LessonWorkflowRequest("Needs improvement", null);
        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/reject")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rejectReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowStatus").value("REJECTED"))
                .andExpect(jsonPath("$.reviewerComment").value("Needs improvement"));

        // Resubmit
        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/resubmit")
                        .with(trainerJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowStatus").value("IN_REVIEW"))
                .andExpect(jsonPath("$.reviewerComment").isEmpty());
    }

    @Test
    @DisplayName("Scheduled approve → APPROVED_SCHEDULED with correct timestamp")
    void approve_withSchedule() throws Exception {
        String lessonId = createLesson("Scheduled Lesson");

        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/submit")
                        .with(adminJwt()))
                .andExpect(status().isOk());

        Instant futureTime = Instant.now().plus(24, ChronoUnit.HOURS);
        LessonWorkflowRequest approveReq = new LessonWorkflowRequest(null, futureTime);

        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/approve")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(approveReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowStatus").value("APPROVED_SCHEDULED"))
                .andExpect(jsonPath("$.scheduledPublishAt").isNotEmpty())
                .andExpect(jsonPath("$.publishedAt").isEmpty());
    }

    @Test
    @DisplayName("422 when TRAINER tries to submit a PUBLISHED lesson")
    void invalidTransition_returns422() throws Exception {
        String lessonId = createLesson("Already Published");

        // Fast path to PUBLISHED
        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/submit")
                        .with(adminJwt()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/approve")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());

        // Try to submit for review again (PUBLISHED → IN_REVIEW is invalid)
        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/submit")
                        .with(adminJwt()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.error.code").value("INVALID_WORKFLOW_TRANSITION"))
                .andExpect(jsonPath("$.error.traceId").isNotEmpty());
    }

    @Test
    @DisplayName("403 when TRAINER tries to approve")
    void trainerCannotApprove() throws Exception {
        String lessonId = createLesson("Approval Test");

        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/submit")
                        .with(adminJwt()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/lessons/" + lessonId + "/workflow/approve")
                        .with(trainerJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("LEARNER cannot see a DRAFT lesson via GET /lessons/{id}")
    void learnerCannotSeeDraftLesson() throws Exception {
        String lessonId = createLesson("Draft-only Lesson");

        mockMvc.perform(get("/api/v1/lessons/" + lessonId)
                        .with(learnerJwt(UUID.randomUUID())))
                .andExpect(status().isNotFound());

        // Admin CAN see it
        mockMvc.perform(get("/api/v1/lessons/" + lessonId)
                        .with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowStatus").value("DRAFT"));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private String createLesson(String title) throws Exception {
        CreateLessonRequest request = new CreateLessonRequest(
                module.getId(), title, null, LessonType.DOCUMENT, null, null);
        String body = mockMvc.perform(post("/api/v1/lessons")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asText();
    }

    private void assertWorkflowStatus(String lessonId, String expected) throws Exception {
        mockMvc.perform(get("/api/v1/lessons/" + lessonId).with(adminJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workflowStatus").value(expected));
    }
}
