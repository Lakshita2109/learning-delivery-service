package com.xebia.lms.learningdelivery.interfaces.rest.v1.engagement;

import com.xebia.lms.learningdelivery.application.engagement.BookmarkUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.common.PageResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateBookmarkRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.BookmarkResponse;
import com.xebia.lms.learningdelivery.security.JwtClaimsExtractor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * REST controller for learner bookmarks.
 */
@RestController
@RequestMapping(AppConstants.API_V1)
@RequiredArgsConstructor
@Tag(name = "Bookmarks", description = "Learner navigation bookmarks on lessons")
public class BookmarkController {

    private final BookmarkUseCase bookmarkUseCase;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    @Operation(summary = "Create a bookmark on a lesson (LEARNER)")
    @PostMapping("/lessons/{lessonId}/bookmarks")
    public ResponseEntity<BookmarkResponse> create(
            @PathVariable UUID lessonId,
            @Valid @RequestBody CreateBookmarkRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                bookmarkUseCase.create(lessonId, request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "List bookmarks for a lesson (LEARNER, own bookmarks only)")
    @GetMapping("/lessons/{lessonId}/bookmarks")
    public ResponseEntity<PageResponse<BookmarkResponse>> list(
            @PathVariable UUID lessonId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(PageResponse.from(
                bookmarkUseCase.listByLesson(lessonId, jwtClaimsExtractor.currentPrincipal(),
                        PageRequest.of(page, Math.min(size, AppConstants.MAX_PAGE_SIZE),
                                Sort.by("timestampSeconds"))),
                b -> b));
    }

    @Operation(summary = "Delete a bookmark (LEARNER, must own the bookmark)")
    @DeleteMapping("/bookmarks/{bookmarkId}")
    public ResponseEntity<Void> delete(@PathVariable UUID bookmarkId) {
        bookmarkUseCase.delete(bookmarkId, jwtClaimsExtractor.currentPrincipal());
        return ResponseEntity.noContent().build();
    }
}
