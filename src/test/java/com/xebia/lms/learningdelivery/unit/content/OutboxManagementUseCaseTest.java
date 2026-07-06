package com.xebia.lms.learningdelivery.unit.content;

import com.xebia.lms.learningdelivery.application.content.OutboxManagementUseCase;
import com.xebia.lms.learningdelivery.domain.shared.AuditAction;
import com.xebia.lms.learningdelivery.domain.shared.OutboxStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.AuditLogJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.OutboxJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.AuditLogJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.OutboxJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.exception.ConflictException;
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
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.*;

/**
 * Unit tests for {@link OutboxManagementUseCase}.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("OutboxManagementUseCase")
class OutboxManagementUseCaseTest {

    @Mock OutboxJpaRepository   outboxRepository;
    @Mock AuditLogJpaRepository auditLogRepository;

    @InjectMocks OutboxManagementUseCase useCase;

    private UUID                   outboxId;
    private OutboxJpaEntity        deadEntry;
    private AuthenticatedPrincipal adminPrincipal;
    private AuthenticatedPrincipal trainerPrincipal;

    @BeforeEach
    void setUp() {
        outboxId = UUID.randomUUID();
        adminPrincipal   = new AuthenticatedPrincipal(UUID.randomUUID(), "ADMIN",   1);
        trainerPrincipal = new AuthenticatedPrincipal(UUID.randomUUID(), "TRAINER", 1);

        deadEntry = OutboxJpaEntity.builder()
                .outboxId(outboxId)
                .aggregateType("LESSON")
                .aggregateId(UUID.randomUUID())
                .eventType("LessonPublishedEvent")
                .payload("{}")
                .idempotencyKey(UUID.randomUUID().toString())
                .status(OutboxStatus.DEAD)
                .attempts(5)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    @Nested
    @DisplayName("replay()")
    class Replay {

        @Test
        @DisplayName("resets DEAD entry to PENDING and creates audit record")
        void replay_success() {
            given(outboxRepository.findById(outboxId)).willReturn(Optional.of(deadEntry));
            given(outboxRepository.save(any())).willReturn(deadEntry);

            useCase.replay(outboxId, adminPrincipal);

            assertThat(deadEntry.getStatus()).isEqualTo(OutboxStatus.PENDING);
            assertThat(deadEntry.getAttempts()).isEqualTo(0);
            assertThat(deadEntry.getNextAttemptAt()).isNull();

            then(auditLogRepository).should().save(any(AuditLogJpaEntity.class));
        }

        @Test
        @DisplayName("throws ResourceNotFoundException for unknown outboxId")
        void replay_notFound() {
            given(outboxRepository.findById(outboxId)).willReturn(Optional.empty());

            assertThatThrownBy(() -> useCase.replay(outboxId, adminPrincipal))
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("throws ConflictException when entry is not DEAD")
        void replay_notDeadStatus() {
            deadEntry.setStatus(OutboxStatus.PENDING);
            given(outboxRepository.findById(outboxId)).willReturn(Optional.of(deadEntry));

            assertThatThrownBy(() -> useCase.replay(outboxId, adminPrincipal))
                    .isInstanceOf(ConflictException.class)
                    .hasMessageContaining("DEAD");
        }

        @Test
        @DisplayName("throws ForbiddenException for non-ADMIN role")
        void replay_forbiddenForTrainer() {
            assertThatThrownBy(() -> useCase.replay(outboxId, trainerPrincipal))
                    .isInstanceOf(ForbiddenException.class);

            then(outboxRepository).shouldHaveNoInteractions();
        }
    }

    @Nested
    @DisplayName("statusSummary()")
    class StatusSummary {

        @Test
        @DisplayName("throws ForbiddenException for non-ADMIN role")
        void statusSummary_forbiddenForTrainer() {
            assertThatThrownBy(() -> useCase.statusSummary(trainerPrincipal))
                    .isInstanceOf(ForbiddenException.class);
        }
    }
}
