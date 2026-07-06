package com.xebia.lms.learningdelivery.interfaces.rest.v1.content;

import com.xebia.lms.learningdelivery.application.content.ManageLessonUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.common.PageResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateLessonRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.ReorderLessonsRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.UpdateLessonRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.LessonResponse;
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

import java.util.List;
import java.util.UUID;

/**
 * REST controller for lesson CRUD and reorder.
 */
@RestController
@RequestMapping(AppConstants.API_V1 + "/lessons")
@RequiredArgsConstructor
@Tag(name = "Lessons", description = "Lesson management and content browsing")
public class LessonController {

    private final ManageLessonUseCase manageLessonUseCase;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    @Operation(summary = "Create a lesson within a module (ADMIN/TRAINER)")
    @PostMapping
    public ResponseEntity<LessonResponse> create(@Valid @RequestBody CreateLessonRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                manageLessonUseCase.create(request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Get a lesson by ID")
    @GetMapping("/{lessonId}")
    public ResponseEntity<LessonResponse> getById(@PathVariable UUID lessonId) {
        return ResponseEntity.ok(manageLessonUseCase.getById(
                lessonId, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "List lessons in a module (learners see PUBLISHED only)")
    @GetMapping
    public ResponseEntity<PageResponse<LessonResponse>> list(
            @RequestParam UUID moduleId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int clampedSize = Math.min(size, AppConstants.MAX_PAGE_SIZE);
        return ResponseEntity.ok(PageResponse.from(
                manageLessonUseCase.listByModule(moduleId,
                        jwtClaimsExtractor.currentPrincipal(),
                        PageRequest.of(page, clampedSize, Sort.by("displayOrder").ascending())),
                l -> l));
    }

    @Operation(summary = "Update lesson metadata (ADMIN/TRAINER)")
    @PutMapping("/{lessonId}")
    public ResponseEntity<LessonResponse> update(
            @PathVariable UUID lessonId,
            @Valid @RequestBody UpdateLessonRequest request) {
        return ResponseEntity.ok(manageLessonUseCase.update(
                lessonId, request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Soft-delete a lesson (ADMIN/TRAINER)")
    @DeleteMapping("/{lessonId}")
    public ResponseEntity<Void> delete(@PathVariable UUID lessonId) {
        manageLessonUseCase.delete(lessonId, jwtClaimsExtractor.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Reorder lessons within a module (ADMIN/TRAINER)")
    @PutMapping("/reorder")
    public ResponseEntity<List<LessonResponse>> reorder(
            @RequestParam UUID moduleId,
            @Valid @RequestBody ReorderLessonsRequest request) {
        return ResponseEntity.ok(manageLessonUseCase.reorder(
                moduleId, request, jwtClaimsExtractor.currentPrincipal()));
    }
}
