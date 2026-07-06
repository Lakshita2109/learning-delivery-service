package com.xebia.lms.learningdelivery.unit.content;

import com.xebia.lms.learningdelivery.application.content.ManageModuleUseCase;
import com.xebia.lms.learningdelivery.application.port.CachePort;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseReferenceJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ModuleJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.AuditLogJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.CourseReferenceJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.ModuleJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateModuleRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.UpdateModuleRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.ModuleResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.ModuleMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import com.xebia.lms.learningdelivery.util.JsonUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

/**
 * Unit tests for {@link ManageModuleUseCase}.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("ManageModuleUseCase")
class ManageModuleUseCaseTest {

    @Mock ModuleJpaRepository        moduleRepository;
    @Mock CourseReferenceJpaRepository courseReferenceRepository;
    @Mock LessonJpaRepository        lessonRepository;
    @Mock AuditLogJpaRepository      auditLogRepository;
    @Mock ModuleMapper               moduleMapper;
    @Mock CachePort                  cachePort;
    @Mock JsonUtil                   jsonUtil;

    @InjectMocks ManageModuleUseCase useCase;

    private UUID courseRefId;
    private UUID moduleId;
    private CourseReferenceJpaEntity courseRef;
    private ModuleJpaEntity          module;
    private AuthenticatedPrincipal   adminPrincipal;
    private AuthenticatedPrincipal   learnerPrincipal;

    @BeforeEach
    void setUp() {
        courseRefId = UUID.randomUUID();
        moduleId    = UUID.randomUUID();

        courseRef = CourseReferenceJpaEntity.builder()
                .id(courseRefId)
                .externalCourseId(UUID.randomUUID())
                .titleCache("Test Course")
                .slugCache("test-course")
                .publishedCache(true)
                .lastSyncedAt(Instant.now())
                .build();

        module = ModuleJpaEntity.builder()
                .id(moduleId)
                .courseReference(courseRef)
                .title("Module 1")
                .description("Intro")
                .displayOrder(0)
                .build();

        adminPrincipal   = new AuthenticatedPrincipal(UUID.randomUUID(), "ADMIN",   1);
        learnerPrincipal = new AuthenticatedPrincipal(UUID.randomUUID(), "LEARNER", 1);
    }

    // ── create ───────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("create()")
    class Create {

        @Test
        @DisplayName("saves module and evicts content tree cache")
        void create_success() {
            CreateModuleRequest request =
                    new CreateModuleRequest(courseRefId, "Module 1", "Intro");

            given(courseReferenceRepository.findActiveById(courseRefId))
                    .willReturn(Optional.of(courseRef));
            given(moduleRepository.findMaxDisplayOrderByCourseReferenceId(courseRefId))
                    .willReturn(-1);
            given(moduleRepository.save(any(ModuleJpaEntity.class))).willReturn(module);
            given(moduleMapper.toResponse(any(ModuleJpaEntity.class), anyLong()))
                    .willReturn(new ModuleResponse(moduleId, courseRefId,
                            "Module 1", "Intro", 0, 0L, Instant.now(), Instant.now()));

            ModuleResponse response = useCase.create(request, adminPrincipal);

            assertThat(response.title()).isEqualTo("Module 1");
            then(moduleRepository).should().save(any(ModuleJpaEntity.class));
            then(cachePort).should().evictContentTree(courseRefId);
        }

        @Test
        @DisplayName("throws ResourceNotFoundException when course reference does not exist")
        void create_courseNotFound() {
            CreateModuleRequest request =
                    new CreateModuleRequest(courseRefId, "Module 1", null);
            given(courseReferenceRepository.findActiveById(courseRefId))
                    .willReturn(Optional.empty());

            assertThatThrownBy(() -> useCase.create(request, adminPrincipal))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("throws ForbiddenException when caller is LEARNER")
        void create_forbiddenForLearner() {
            CreateModuleRequest request =
                    new CreateModuleRequest(courseRefId, "Module 1", null);

            assertThatThrownBy(() -> useCase.create(request, learnerPrincipal))
                    .isInstanceOf(ForbiddenException.class);

            then(courseReferenceRepository).shouldHaveNoInteractions();
        }

        @Test
        @DisplayName("assigns displayOrder = max + 1")
        void create_assignsNextOrder() {
            CreateModuleRequest request =
                    new CreateModuleRequest(courseRefId, "Module 2", null);

            given(courseReferenceRepository.findActiveById(courseRefId))
                    .willReturn(Optional.of(courseRef));
            given(moduleRepository.findMaxDisplayOrderByCourseReferenceId(courseRefId))
                    .willReturn(3);  // existing max order is 3
            given(moduleRepository.save(any())).willAnswer(inv -> {
                ModuleJpaEntity saved = inv.getArgument(0);
                assertThat(saved.getDisplayOrder()).isEqualTo(4);
                return saved;
            });
            given(moduleMapper.toResponse(any(ModuleJpaEntity.class), anyLong()))
                    .willReturn(new ModuleResponse(moduleId, courseRefId,
                            "Module 2", null, 4, 0L, Instant.now(), Instant.now()));

            useCase.create(request, adminPrincipal);
        }
    }

    // ── update ───────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("update()")
    class Update {

        @Test
        @DisplayName("updates title and description, evicts caches")
        void update_success() {
            UpdateModuleRequest request = new UpdateModuleRequest("Updated Title", "New Desc");

            given(moduleRepository.findActiveById(moduleId)).willReturn(Optional.of(module));
            given(moduleRepository.save(module)).willReturn(module);
            given(lessonRepository.countByModule_IdAndDeletedAtIsNull(moduleId)).willReturn(2L);
            given(moduleMapper.toResponse(any(ModuleJpaEntity.class), anyLong()))
                    .willReturn(new ModuleResponse(moduleId, courseRefId,
                            "Updated Title", "New Desc", 0, 2L, Instant.now(), Instant.now()));

            ModuleResponse response = useCase.update(moduleId, request, adminPrincipal);

            assertThat(response.title()).isEqualTo("Updated Title");
            then(cachePort).should().evictModule(moduleId);
            then(cachePort).should().evictContentTree(courseRefId);
        }

        @Test
        @DisplayName("throws ResourceNotFoundException for unknown moduleId")
        void update_notFound() {
            UpdateModuleRequest request = new UpdateModuleRequest("X", null);
            given(moduleRepository.findActiveById(moduleId)).willReturn(Optional.empty());

            assertThatThrownBy(() -> useCase.update(moduleId, request, adminPrincipal))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    // ── delete ───────────────────────────────────────────────────────────────

    @Nested
    @DisplayName("delete()")
    class Delete {

        @Test
        @DisplayName("soft-deletes the module and decrements subsequent orders")
        void delete_success() {
            given(moduleRepository.findActiveById(moduleId)).willReturn(Optional.of(module));
            given(jsonUtil.toJson(any())).willReturn("{}");

            useCase.delete(moduleId, adminPrincipal);

            assertThat(module.getDeletedAt()).isNotNull();
            then(moduleRepository).should().save(module);
            then(moduleRepository).should()
                    .decrementOrderAfterDelete(courseRefId, module.getDisplayOrder());
            then(cachePort).should().evictModule(moduleId);
            then(cachePort).should().evictContentTree(courseRefId);
            then(auditLogRepository).should().save(any());
        }
    }
}
