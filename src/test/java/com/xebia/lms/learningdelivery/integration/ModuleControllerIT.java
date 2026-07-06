package com.xebia.lms.learningdelivery.integration;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseReferenceJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.CourseReferenceJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.ModuleJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateModuleRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.UpdateModuleRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for the module management REST API.
 *
 * <p>Uses a real PostgreSQL database (Testcontainers) with full Flyway migrations.
 * Tests exercise the full request → controller → use case → JPA → DB → response path.
 */
@DisplayName("Module API — Integration")
class ModuleControllerIT extends AbstractIntegrationTest {

    @Autowired CourseReferenceJpaRepository courseReferenceRepository;
    @Autowired ModuleJpaRepository          moduleRepository;

    private CourseReferenceJpaEntity courseRef;

    @BeforeEach
    void insertCourseReference() {
        courseRef = courseReferenceRepository.save(
                CourseReferenceJpaEntity.builder()
                        .externalCourseId(UUID.randomUUID())
                        .titleCache("Test Course")
                        .slugCache("test-course")
                        .publishedCache(true)
                        .lastSyncedAt(Instant.now())
                        .build());
    }

    @AfterEach
    void cleanUp() {
        moduleRepository.deleteAll();
        courseReferenceRepository.deleteAll();
    }

    // ── POST /api/v1/modules ─────────────────────────────────────────────────

    @Nested
    @DisplayName("POST /api/v1/modules")
    class CreateModule {

        @Test
        @DisplayName("201 + module body when ADMIN creates a module")
        void create_admin_success() throws Exception {
            CreateModuleRequest request =
                    new CreateModuleRequest(courseRef.getId(), "Module 1", "Intro to module");

            mockMvc.perform(post("/api/v1/modules")
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .header("Idempotency-Key", UUID.randomUUID().toString()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.title").value("Module 1"))
                    .andExpect(jsonPath("$.courseReferenceId").value(courseRef.getId().toString()))
                    .andExpect(jsonPath("$.displayOrder").value(0))
                    .andExpect(jsonPath("$.id").isNotEmpty());
        }

        @Test
        @DisplayName("201 when TRAINER creates a module")
        void create_trainer_success() throws Exception {
            CreateModuleRequest request =
                    new CreateModuleRequest(courseRef.getId(), "Trainer Module", null);

            mockMvc.perform(post("/api/v1/modules")
                            .with(trainerJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .header("Idempotency-Key", UUID.randomUUID().toString()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.title").value("Trainer Module"));
        }

        @Test
        @DisplayName("403 when LEARNER tries to create a module")
        void create_learner_forbidden() throws Exception {
            CreateModuleRequest request =
                    new CreateModuleRequest(courseRef.getId(), "Module", null);

            mockMvc.perform(post("/api/v1/modules")
                            .with(learnerJwt(UUID.randomUUID()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .header("Idempotency-Key", UUID.randomUUID().toString()))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.error.code").value("FORBIDDEN"));
        }

        @Test
        @DisplayName("400 when title is missing")
        void create_missingTitle() throws Exception {
            String body = """
                    { "courseReferenceId": "%s", "title": "" }
                    """.formatted(courseRef.getId());

            mockMvc.perform(post("/api/v1/modules")
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body)
                            .header("Idempotency-Key", UUID.randomUUID().toString()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"));
        }

        @Test
        @DisplayName("401 when no JWT is supplied")
        void create_unauthenticated() throws Exception {
            mockMvc.perform(post("/api/v1/modules")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{}"))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("404 when course reference does not exist")
        void create_courseRefNotFound() throws Exception {
            CreateModuleRequest request =
                    new CreateModuleRequest(UUID.randomUUID(), "Module", null);

            mockMvc.perform(post("/api/v1/modules")
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(request))
                            .header("Idempotency-Key", UUID.randomUUID().toString()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
        }

        @Test
        @DisplayName("assigns ascending displayOrder to successive modules")
        void create_assignsAscendingOrder() throws Exception {
            for (int i = 0; i < 3; i++) {
                CreateModuleRequest request =
                        new CreateModuleRequest(courseRef.getId(), "Module " + i, null);

                mockMvc.perform(post("/api/v1/modules")
                                .with(adminJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(objectMapper.writeValueAsString(request))
                                .header("Idempotency-Key", UUID.randomUUID().toString()))
                        .andExpect(status().isCreated())
                        .andExpect(jsonPath("$.displayOrder").value(i));
            }
        }
    }

    // ── GET /api/v1/modules/{moduleId} ────────────────────────────────────────

    @Nested
    @DisplayName("GET /api/v1/modules/{moduleId}")
    class GetModule {

        @Test
        @DisplayName("200 + module body for existing module")
        void get_success() throws Exception {
            // Create a module first
            CreateModuleRequest create =
                    new CreateModuleRequest(courseRef.getId(), "Readable Module", "desc");

            String createResponse = mockMvc.perform(post("/api/v1/modules")
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(create))
                            .header("Idempotency-Key", UUID.randomUUID().toString()))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();

            String moduleId = objectMapper.readTree(createResponse).get("id").asText();

            mockMvc.perform(get("/api/v1/modules/" + moduleId)
                            .with(adminJwt()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(moduleId))
                    .andExpect(jsonPath("$.title").value("Readable Module"))
                    .andExpect(jsonPath("$.description").value("desc"));
        }

        @Test
        @DisplayName("404 for unknown moduleId")
        void get_notFound() throws Exception {
            mockMvc.perform(get("/api/v1/modules/" + UUID.randomUUID())
                            .with(adminJwt()))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.error.traceId").isNotEmpty());
        }
    }

    // ── PUT /api/v1/modules/{moduleId} ───────────────────────────────────────

    @Nested
    @DisplayName("PUT /api/v1/modules/{moduleId}")
    class UpdateModule {

        @Test
        @DisplayName("200 + updated module after successful update")
        void update_success() throws Exception {
            String moduleId = createModuleAndGetId("Original Title");

            UpdateModuleRequest update = new UpdateModuleRequest("Updated Title", "New desc");

            mockMvc.perform(put("/api/v1/modules/" + moduleId)
                            .with(adminJwt())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(update))
                            .header("Idempotency-Key", UUID.randomUUID().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Updated Title"))
                    .andExpect(jsonPath("$.description").value("New desc"));
        }
    }

    // ── DELETE /api/v1/modules/{moduleId} ────────────────────────────────────

    @Nested
    @DisplayName("DELETE /api/v1/modules/{moduleId}")
    class DeleteModule {

        @Test
        @DisplayName("204 on successful soft-delete")
        void delete_success() throws Exception {
            String moduleId = createModuleAndGetId("To Delete");

            mockMvc.perform(delete("/api/v1/modules/" + moduleId)
                            .with(adminJwt()))
                    .andExpect(status().isNoContent());

            // Subsequent GET should return 404
            mockMvc.perform(get("/api/v1/modules/" + moduleId)
                            .with(adminJwt()))
                    .andExpect(status().isNotFound());
        }
    }

    // ── Error envelope shape ─────────────────────────────────────────────────

    @Test
    @DisplayName("error response has the SDD-mandated envelope shape")
    void errorEnvelope_shape() throws Exception {
        mockMvc.perform(get("/api/v1/modules/" + UUID.randomUUID())
                        .with(adminJwt()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").exists())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.error.message").isString())
                .andExpect(jsonPath("$.error.traceId").isString());
    }

    // ── List ─────────────────────────────────────────────────────────────────

    @Test
    @DisplayName("GET /api/v1/modules returns paginated response with platform shape")
    void list_paginationShape() throws Exception {
        createModuleAndGetId("Module A");
        createModuleAndGetId("Module B");

        mockMvc.perform(get("/api/v1/modules")
                        .with(adminJwt())
                        .param("courseReferenceId", courseRef.getId().toString())
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items", hasSize(2)))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.total").value(2));
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private String createModuleAndGetId(String title) throws Exception {
        CreateModuleRequest request = new CreateModuleRequest(courseRef.getId(), title, null);
        String body = mockMvc.perform(post("/api/v1/modules")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("id").asText();
    }
}
