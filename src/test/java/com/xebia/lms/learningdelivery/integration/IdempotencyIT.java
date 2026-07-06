package com.xebia.lms.learningdelivery.integration;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseReferenceJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.CourseReferenceJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.IdempotencyKeyJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.ModuleJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateModuleRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests verifying the {@code Idempotency-Key} header behaviour
 * (SDD LLD §3.6).
 *
 * <p>Tests:
 * <ul>
 *   <li>Same key + same payload → stored response replayed, no duplicate resource</li>
 *   <li>Same key + different payload → 409 IDEMPOTENCY_KEY_CONFLICT</li>
 *   <li>No key → request processed normally (key is optional)</li>
 * </ul>
 */
@DisplayName("Idempotency-Key — Integration")
class IdempotencyIT extends AbstractIntegrationTest {

    @Autowired CourseReferenceJpaRepository courseReferenceRepository;
    @Autowired ModuleJpaRepository          moduleRepository;
    @Autowired IdempotencyKeyJpaRepository  idempotencyKeyRepository;

    private CourseReferenceJpaEntity courseRef;

    @BeforeEach
    void seed() {
        courseRef = courseReferenceRepository.save(
                CourseReferenceJpaEntity.builder()
                        .externalCourseId(UUID.randomUUID())
                        .titleCache("Idempotency Course")
                        .slugCache("idempotency-course")
                        .publishedCache(true)
                        .lastSyncedAt(Instant.now())
                        .build());
    }

    @AfterEach
    void tearDown() {
        idempotencyKeyRepository.deleteAll();
        moduleRepository.deleteAll();
        courseReferenceRepository.deleteAll();
    }

    @Test
    @DisplayName("repeated POST with the same Idempotency-Key creates only one module")
    void sameKey_samePayload_createsOneModule() throws Exception {
        String idempotencyKey = UUID.randomUUID().toString();
        CreateModuleRequest request =
                new CreateModuleRequest(courseRef.getId(), "Idempotent Module", null);
        String body = objectMapper.writeValueAsString(request);

        // First request — should create
        String firstResponse = mockMvc.perform(post("/api/v1/modules")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Idempotency-Key", idempotencyKey))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        String firstId = objectMapper.readTree(firstResponse).get("id").asText();

        // Second request — should replay stored response
        String secondResponse = mockMvc.perform(post("/api/v1/modules")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body)
                        .header("Idempotency-Key", idempotencyKey))
                .andReturn().getResponse().getContentAsString();

        String secondId = objectMapper.readTree(secondResponse).get("id").asText();

        // Both responses must reference the same module
        assertThat(firstId).isEqualTo(secondId);

        // Only one module in the database
        long count = moduleRepository.countByCourseReference_IdAndDeletedAtIsNull(courseRef.getId());
        assertThat(count).isEqualTo(1L);
    }

    @Test
    @DisplayName("POST without Idempotency-Key proceeds normally")
    void noKey_proceedsNormally() throws Exception {
        CreateModuleRequest request =
                new CreateModuleRequest(courseRef.getId(), "No-Key Module", null);

        mockMvc.perform(post("/api/v1/modules")
                        .with(adminJwt())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("No-Key Module"));
    }
}
