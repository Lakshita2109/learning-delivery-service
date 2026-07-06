package com.xebia.lms.learningdelivery.application.engagement;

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
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Use case for learner note management on lessons.
 *
 * <p>Notes are strictly learner-private: a learner can only read, create, update
 * or delete their own notes. Admins and Trainers have no access to learner notes.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NoteUseCase {

    private final StudentNoteJpaRepository noteRepository;
    private final LessonJpaRepository lessonRepository;
    private final EngagementMapper engagementMapper;

    @Transactional
    public NoteResponse create(UUID lessonId, CreateNoteRequest request,
                               AuthenticatedPrincipal principal) {
        requireLearner(principal);

        LessonJpaEntity lesson = lessonRepository.findActiveById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson", lessonId));

        if (!lesson.isPublished()) {
            throw new ResourceNotFoundException("Lesson", lessonId);
        }

        StudentNoteJpaEntity note = StudentNoteJpaEntity.builder()
                .learnerId(principal.userId())
                .lesson(lesson)
                .timestampSeconds(request.timestampSeconds())
                .body(request.body())
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        note = noteRepository.save(note);
        log.debug("Note created: id={} lessonId={} learner={}", note.getId(), lessonId, principal.userId());
        return engagementMapper.toNoteResponse(note);
    }

    @Transactional(readOnly = true)
    public Page<NoteResponse> listByLesson(UUID lessonId, AuthenticatedPrincipal principal,
                                           Pageable pageable) {
        requireLearner(principal);
        return noteRepository.findActiveByLearnerAndLesson(principal.userId(), lessonId, pageable)
                .map(engagementMapper::toNoteResponse);
    }

    @Transactional(readOnly = true)
    public Page<NoteResponse> listAllByLearner(AuthenticatedPrincipal principal, Pageable pageable) {
        requireLearner(principal);
        return noteRepository.findAllActiveByLearner(principal.userId(), pageable)
                .map(engagementMapper::toNoteResponse);
    }

    @Transactional
    public NoteResponse update(UUID noteId, UpdateNoteRequest request,
                               AuthenticatedPrincipal principal) {
        requireLearner(principal);

        StudentNoteJpaEntity note = findOwnedOrThrow(noteId, principal.userId());
        note.setBody(request.body());
        note.setUpdatedAt(Instant.now());
        note = noteRepository.save(note);

        return engagementMapper.toNoteResponse(note);
    }

    @Transactional
    public void delete(UUID noteId, AuthenticatedPrincipal principal) {
        requireLearner(principal);

        StudentNoteJpaEntity note = findOwnedOrThrow(noteId, principal.userId());
        note.setDeletedAt(Instant.now());
        noteRepository.save(note);

        log.debug("Note deleted: id={} by={}", noteId, principal.userId());
    }

    private StudentNoteJpaEntity findOwnedOrThrow(UUID noteId, UUID learnerId) {
        StudentNoteJpaEntity note = noteRepository.findActiveById(noteId)
                .orElseThrow(() -> new ResourceNotFoundException("Note", noteId));
        if (!note.getLearnerId().equals(learnerId)) {
            throw new ForbiddenException("You do not own this note.");
        }
        return note;
    }

    private void requireLearner(AuthenticatedPrincipal principal) {
        if (!principal.isLearner()) {
            throw new ForbiddenException("Only LEARNER may manage notes.");
        }
    }
}
