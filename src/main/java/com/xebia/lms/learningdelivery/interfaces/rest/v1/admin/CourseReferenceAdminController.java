package com.xebia.lms.learningdelivery.interfaces.rest.v1.admin;

import com.xebia.lms.learningdelivery.application.content.CourseReferenceUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.common.PageResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateCourseReferenceRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.SyncCourseReferenceRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.CourseReferenceResponse;
import com.xebia.lms.learningdelivery.security.JwtClaimsExtractor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Admin REST controller for course reference cache management.
 *
 * <p>Course references are lightweight, read-only projections of courses owned
 * by the Course Service. These endpoints allow:
 * <ul>
 *   <li>Admins to manually register or sync a course reference (reconciliation)</li>
 *   <li>Internal event consumers to call register/sync programmatically</li>
 * </ul>
 *
 * <p>Only ADMIN role may write to these endpoints (TRAINER and LEARNER are read-only).
 */
@RestController
@RequestMapping(AppConstants.API_V1 + "/admin/course-references")
@RequiredArgsConstructor
@Tag(name = "Admin — Course References",
        description = "Admin management of the course-reference cache (ADMIN only)")
public class CourseReferenceAdminController {

    private final CourseReferenceUseCase courseReferenceUseCase;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    @Operation(summary = "Register a new course reference cache entry (ADMIN)")
    @PostMapping
    public ResponseEntity<CourseReferenceResponse> register(
            @Valid @RequestBody CreateCourseReferenceRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(courseReferenceUseCase.register(
                        request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Sync cached metadata for a course reference (ADMIN)")
    @PutMapping("/{courseReferenceId}/sync")
    public ResponseEntity<CourseReferenceResponse> sync(
            @PathVariable UUID courseReferenceId,
            @Valid @RequestBody SyncCourseReferenceRequest request) {
        return ResponseEntity.ok(courseReferenceUseCase.sync(
                courseReferenceId, request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Get a course reference by internal ID")
    @GetMapping("/{courseReferenceId}")
    public ResponseEntity<CourseReferenceResponse> getById(
            @PathVariable UUID courseReferenceId) {
        return ResponseEntity.ok(courseReferenceUseCase.getById(courseReferenceId));
    }

    @Operation(summary = "Get a course reference by Course Service external course ID")
    @GetMapping("/by-external-id/{externalCourseId}")
    public ResponseEntity<CourseReferenceResponse> getByExternalId(
            @PathVariable UUID externalCourseId) {
        return ResponseEntity.ok(courseReferenceUseCase.getByExternalId(externalCourseId));
    }

    @Operation(summary = "List all active course references (paginated)")
    @GetMapping
    public ResponseEntity<PageResponse<CourseReferenceResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int clampedSize = Math.min(size, AppConstants.MAX_PAGE_SIZE);
        return ResponseEntity.ok(PageResponse.from(
                courseReferenceUseCase.list(PageRequest.of(page, clampedSize)),
                c -> c));
    }

    @Operation(summary = "Soft-delete a course reference (ADMIN)")
    @DeleteMapping("/{courseReferenceId}")
    public ResponseEntity<Void> delete(@PathVariable UUID courseReferenceId) {
        courseReferenceUseCase.delete(courseReferenceId,
                jwtClaimsExtractor.currentPrincipal());
        return ResponseEntity.noContent().build();
    }
}
