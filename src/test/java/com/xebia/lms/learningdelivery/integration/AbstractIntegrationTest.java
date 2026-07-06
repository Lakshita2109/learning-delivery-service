package com.xebia.lms.learningdelivery.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.xebia.lms.learningdelivery.application.port.CachePort;
import com.xebia.lms.learningdelivery.application.port.EnrollmentCheckPort;
import com.xebia.lms.learningdelivery.application.port.StoragePort;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

/**
 * Base class for all Spring Boot integration tests.
 *
 * <p>Provisions a real PostgreSQL database via Testcontainers (shared across all
 * integration tests in a JVM run for speed). Flyway runs all migrations against it.
 *
 * <p>External dependencies (S3, Redis cache, Enrollment Service) are replaced with
 * {@link MockBean}s so tests are deterministic and fast.
 *
 * <p>JWT authentication uses Spring Security's
 * {@link org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors#jwt()}
 * to avoid the need for a real JWKS endpoint.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
public abstract class AbstractIntegrationTest {

    // Shared container — started once per JVM, reused by all IT classes
    @Container
    static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("learning_delivery_test")
                    .withUsername("test_user")
                    .withPassword("test_pass")
                    .withStartupTimeout(Duration.ofSeconds(60));

    @DynamicPropertySource
    static void overrideDataSourceProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url",      POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        // Disable Redis in tests
        registry.add("spring.cache.type", () -> "none");
        registry.add("spring.data.redis.host", () -> "localhost");
        registry.add("spring.data.redis.port", () -> "6379");
        // Disable outbox relay and schedulers
        registry.add("app.outbox.relay.enabled",                  () -> "false");
        registry.add("app.scheduler.publish.enabled",             () -> "false");
        registry.add("app.scheduler.idempotency-cleanup.enabled", () -> "false");
    }

    @Autowired protected MockMvc mockMvc;
    @Autowired protected ObjectMapper objectMapper;

    /** Mock out S3: always return a fake presigned URL. */
    @MockBean protected StoragePort storagePort;

    /** Mock out Redis cache: always report a cache miss so logic executes. */
    @MockBean protected CachePort cachePort;

    /** Mock out Enrollment Service: default to enrolled = true. */
    @MockBean protected EnrollmentCheckPort enrollmentCheckPort;

    @BeforeEach
    void setUpCommonMocks() {
        // S3 presign stubs
        given(storagePort.generatePresignedGetUrl(anyString(), anyString(), any()))
                .willReturn("https://s3.example.com/test-presigned-url");
        given(storagePort.generatePresignedPutUrl(anyString(), anyString(), anyString(), any()))
                .willReturn("https://s3.example.com/test-upload-url");
        given(storagePort.objectExists(anyString(), anyString())).willReturn(true);

        // Cache: always miss so real code path runs
        given(cachePort.getEnrollment(any(UUID.class), any(UUID.class)))
                .willReturn(Optional.empty());

        // Enrollment: default enrolled = true
        given(enrollmentCheckPort.isEnrolled(any(UUID.class), any(UUID.class)))
                .willReturn(true);
    }

    // ── JWT helpers ──────────────────────────────────────────────────────────

    /** Returns a JWT {@code RequestPostProcessor} with ADMIN role. */
    protected static org.springframework.test.web.servlet.request.RequestPostProcessor adminJwt() {
        UUID userId = UUID.randomUUID();
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))
                .jwt(b -> b.subject(userId.toString())
                           .claim("userId", userId.toString())
                           .claim("role", "ADMIN")
                           .claim("permissionVersion", 1));
    }

    /** Returns a JWT {@code RequestPostProcessor} with TRAINER role. */
    protected static org.springframework.test.web.servlet.request.RequestPostProcessor trainerJwt() {
        UUID userId = UUID.randomUUID();
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_TRAINER"))
                .jwt(b -> b.subject(userId.toString())
                           .claim("userId", userId.toString())
                           .claim("role", "TRAINER")
                           .claim("permissionVersion", 1));
    }

    /** Returns a JWT {@code RequestPostProcessor} with LEARNER role and a fixed learnerId. */
    protected static org.springframework.test.web.servlet.request.RequestPostProcessor learnerJwt(UUID learnerId) {
        return org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                .jwt()
                .authorities(new SimpleGrantedAuthority("ROLE_LEARNER"))
                .jwt(b -> b.subject(learnerId.toString())
                           .claim("userId", learnerId.toString())
                           .claim("role", "LEARNER")
                           .claim("permissionVersion", 1));
    }
}
