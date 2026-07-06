package com.xebia.lms.learningdelivery.interfaces.rest.v1.engagement;

import com.xebia.lms.learningdelivery.application.engagement.NoteUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.common.PageResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateNoteRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.UpdateNoteRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.NoteResponse;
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
 * REST controller for learner notes on lessons.
 */
@RestController
@RequestMapping(AppConstants.API_V1)
@RequiredArgsConstructor
@Tag(name = "Notes", description = "Learner-private timestamp-anchored notes on lessons")
public class NoteController {

    private final NoteUseCase noteUseCase;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    @Operation(summary = "Create a note on a lesson (LEARNER)")
    @PostMapping("/lessons/{lessonId}/notes")
    public ResponseEntity<NoteResponse> create(
            @PathVariable UUID lessonId,
            @Valid @RequestBody CreateNoteRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                noteUseCase.create(lessonId, request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "List notes for a lesson (LEARNER, own notes only)")
    @GetMapping("/lessons/{lessonId}/notes")
    public ResponseEntity<PageResponse<NoteResponse>> listByLesson(
            @PathVariable UUID lessonId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(PageResponse.from(
                noteUseCase.listByLesson(lessonId, jwtClaimsExtractor.currentPrincipal(),
                        PageRequest.of(page, Math.min(size, AppConstants.MAX_PAGE_SIZE),
                                Sort.by("timestampSeconds"))),
                n -> n));
    }

    @Operation(summary = "List all notes for the current learner across all lessons")
    @GetMapping("/notes")
    public ResponseEntity<PageResponse<NoteResponse>> listAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(PageResponse.from(
                noteUseCase.listAllByLearner(jwtClaimsExtractor.currentPrincipal(),
                        PageRequest.of(page, Math.min(size, AppConstants.MAX_PAGE_SIZE))),
                n -> n));
    }

    @Operation(summary = "Update a note's body (LEARNER, must own the note)")
    @PutMapping("/notes/{noteId}")
    public ResponseEntity<NoteResponse> update(
            @PathVariable UUID noteId,
            @Valid @RequestBody UpdateNoteRequest request) {
        return ResponseEntity.ok(noteUseCase.update(
                noteId, request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Delete a note (LEARNER, must own the note)")
    @DeleteMapping("/notes/{noteId}")
    public ResponseEntity<Void> delete(@PathVariable UUID noteId) {
        noteUseCase.delete(noteId, jwtClaimsExtractor.currentPrincipal());
        return ResponseEntity.noContent().build();
    }
}
