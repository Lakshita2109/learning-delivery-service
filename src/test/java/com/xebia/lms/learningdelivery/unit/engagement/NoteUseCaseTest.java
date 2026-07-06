package com.xebia.lms.learningdelivery.unit.engagement;

import com.xebia.lms.learningdelivery.application.engagement.NoteUseCase;
import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.StudentNoteJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.StudentNoteJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateNoteRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.UpdateNoteRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.NoteResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.EngagementMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.*;

/**
 * Unit tests for {@link NoteUseCase}.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("NoteUseCase")
class NoteUseCaseTest {

    @Mock StudentNoteJpaRepository noteRepository;
    @Mock LessonJpaRepository      lessonRepository;
    @Mock EngagementMapper         engagementMapper;

    @InjectMocks NoteUseCase useCase;

    private UUID                  learnerId;
    private UUID                  lessonId;
    private UUID                  noteId;
    private LessonJpaEntity       publishedLesson;
    private StudentNoteJpaEntity  note;
    private AuthenticatedPrincipal learnerPrincipal;
    private AuthenticatedPrincipal adminPrincipal;

    @BeforeEach
    void setUp() {
        learnerId = UUID.randomUUID();
        lessonId  = UUID.randomUUID();
        noteId    = UUID.randomUUID();

        learnerPrincipal = new AuthenticatedPrincipal(learnerId,          "LEARNER", 1);
        adminPrincipal   = new AuthenticatedPrincipal(UUID.randomUUID(), "ADMIN",   1);

        publishedLesson = LessonJpaEntity.builder()
                .id(lessonId)
                .title("Lesson")
                .lessonType(LessonType.DOCUMENT)
                .displayOrder(0)
                .workflowStatus(LessonWorkflowStatus.PUBLISHED)
                .publishedAt(Instant.now())
                .build();

        note = StudentNoteJpaEntity.builder()
                .id(noteId)
                .learnerId(learnerId)
                .lesson(publishedLesson)
                .timestampSeconds(new BigDecimal("30.0"))
                .body("My note")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();
    }

    @Nested
    @DisplayName("create()")
    class Create {

        @Test
        @DisplayName("saves note for LEARNER on a PUBLISHED lesson")
        void create_success() {
            CreateNoteRequest req =
                    new CreateNoteRequest(new BigDecimal("30.0"), "My note");
            given(lessonRepository.findActiveById(lessonId))
                    .willReturn(Optional.of(publishedLesson));
            given(noteRepository.save(any())).willReturn(note);
            given(engagementMapper.toNoteResponse(note))
                    .willReturn(new NoteResponse(noteId, lessonId,
                            new BigDecimal("30.0"), "My note", Instant.now(), Instant.now()));

            NoteResponse response = useCase.create(lessonId, req, learnerPrincipal);

            assertThat(response.body()).isEqualTo("My note");
            then(noteRepository).should().save(any(StudentNoteJpaEntity.class));
        }

        @Test
        @DisplayName("throws ForbiddenException for ADMIN role")
        void create_forbiddenForAdmin() {
            assertThatThrownBy(() -> useCase.create(lessonId,
                    new CreateNoteRequest(BigDecimal.ZERO, "note"), adminPrincipal))
                    .isInstanceOf(ForbiddenException.class);
        }

        @Test
        @DisplayName("throws ResourceNotFoundException for unpublished lesson")
        void create_unpublishedLesson() {
            publishedLesson.setWorkflowStatus(LessonWorkflowStatus.DRAFT);
            given(lessonRepository.findActiveById(lessonId))
                    .willReturn(Optional.of(publishedLesson));

            assertThatThrownBy(() -> useCase.create(lessonId,
                    new CreateNoteRequest(BigDecimal.ZERO, "note"), learnerPrincipal))
                    .isInstanceOf(ResourceNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("update()")
    class Update {

        @Test
        @DisplayName("updates note body")
        void update_success() {
            given(noteRepository.findActiveById(noteId)).willReturn(Optional.of(note));
            given(noteRepository.save(note)).willReturn(note);
            given(engagementMapper.toNoteResponse(note))
                    .willReturn(new NoteResponse(noteId, lessonId,
                            new BigDecimal("30.0"), "Updated", Instant.now(), Instant.now()));

            NoteResponse response = useCase.update(noteId,
                    new UpdateNoteRequest("Updated"), learnerPrincipal);

            assertThat(response.body()).isEqualTo("Updated");
        }

        @Test
        @DisplayName("throws ForbiddenException when learner does not own the note")
        void update_notOwner() {
            note.setLearnerId(UUID.randomUUID()); // different learner owns the note
            given(noteRepository.findActiveById(noteId)).willReturn(Optional.of(note));

            assertThatThrownBy(() -> useCase.update(noteId,
                    new UpdateNoteRequest("Hack"), learnerPrincipal))
                    .isInstanceOf(ForbiddenException.class);
        }
    }

    @Nested
    @DisplayName("delete()")
    class Delete {

        @Test
        @DisplayName("soft-deletes the note")
        void delete_success() {
            given(noteRepository.findActiveById(noteId)).willReturn(Optional.of(note));
            given(noteRepository.save(note)).willReturn(note);

            useCase.delete(noteId, learnerPrincipal);

            assertThat(note.getDeletedAt()).isNotNull();
        }
    }
}
