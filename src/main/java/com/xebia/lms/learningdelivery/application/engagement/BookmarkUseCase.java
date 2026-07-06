package com.xebia.lms.learningdelivery.application.engagement;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.BookmarkJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.BookmarkJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateBookmarkRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.BookmarkResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ConflictException;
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
 * Use case for learner bookmark management on lessons.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookmarkUseCase {

    private final BookmarkJpaRepository bookmarkRepository;
    private final LessonJpaRepository lessonRepository;
    private final EngagementMapper engagementMapper;

    @Transactional
    public BookmarkResponse create(UUID lessonId, CreateBookmarkRequest request,
                                   AuthenticatedPrincipal principal) {
        requireLearner(principal);

        LessonJpaEntity lesson = lessonRepository.findActiveById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson", lessonId));

        if (!lesson.isPublished()) {
            throw new ResourceNotFoundException("Lesson", lessonId);
        }

        boolean duplicate = bookmarkRepository
                .existsByLearnerIdAndLesson_IdAndTimestampSecondsAndDeletedAtIsNull(
                        principal.userId(), lessonId, request.timestampSeconds());
        if (duplicate) {
            throw new ConflictException(
                    "A bookmark already exists at " + request.timestampSeconds() + "s in this lesson.");
        }

        BookmarkJpaEntity bookmark = BookmarkJpaEntity.builder()
                .learnerId(principal.userId())
                .lesson(lesson)
                .timestampSeconds(request.timestampSeconds())
                .label(request.label())
                .createdAt(Instant.now())
                .build();

        bookmark = bookmarkRepository.save(bookmark);
        log.debug("Bookmark created: id={} lessonId={}", bookmark.getId(), lessonId);
        return engagementMapper.toBookmarkResponse(bookmark);
    }

    @Transactional(readOnly = true)
    public Page<BookmarkResponse> listByLesson(UUID lessonId, AuthenticatedPrincipal principal,
                                               Pageable pageable) {
        requireLearner(principal);
        return bookmarkRepository.findActiveByLearnerAndLesson(principal.userId(), lessonId, pageable)
                .map(engagementMapper::toBookmarkResponse);
    }

    @Transactional
    public void delete(UUID bookmarkId, AuthenticatedPrincipal principal) {
        requireLearner(principal);

        BookmarkJpaEntity bookmark = bookmarkRepository.findActiveById(bookmarkId)
                .orElseThrow(() -> new ResourceNotFoundException("Bookmark", bookmarkId));

        if (!bookmark.getLearnerId().equals(principal.userId())) {
            throw new ForbiddenException("You do not own this bookmark.");
        }

        bookmark.setDeletedAt(Instant.now());
        bookmarkRepository.save(bookmark);

        log.debug("Bookmark deleted: id={} by={}", bookmarkId, principal.userId());
    }

    private void requireLearner(AuthenticatedPrincipal principal) {
        if (!principal.isLearner()) {
            throw new ForbiddenException("Only LEARNER may manage bookmarks.");
        }
    }
}
