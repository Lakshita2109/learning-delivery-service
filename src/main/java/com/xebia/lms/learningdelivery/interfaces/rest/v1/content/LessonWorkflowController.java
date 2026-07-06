package com.xebia.lms.learningdelivery.interfaces.rest.v1.content;

import com.xebia.lms.learningdelivery.application.content.LessonWorkflowUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.request.LessonWorkflowRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.LessonResponse;
import com.xebia.lms.learningdelivery.security.JwtClaimsExtractor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * REST controller for lesson publication workflow transitions.
 */
@RestController
@RequestMapping(AppConstants.API_V1 + "/lessons/{lessonId}/workflow")
@RequiredArgsConstructor
@Tag(name = "Lesson Workflow", description = "Lesson publication workflow: submit, approve, reject, publish, unpublish")
public class LessonWorkflowController {

    private final LessonWorkflowUseCase lessonWorkflowUseCase;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    @Operation(summary = "Submit a DRAFT lesson for review (ADMIN/TRAINER)")
    @PostMapping("/submit")
    public ResponseEntity<LessonResponse> submit(@PathVariable UUID lessonId) {
        return ResponseEntity.ok(lessonWorkflowUseCase.submitForReview(
                lessonId, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Approve a lesson in review (ADMIN). Pass scheduledPublishAt to schedule.")
    @PostMapping("/approve")
    public ResponseEntity<LessonResponse> approve(
            @PathVariable UUID lessonId,
            @Valid @RequestBody(required = false) LessonWorkflowRequest request) {
        LessonWorkflowRequest req = request != null ? request : new LessonWorkflowRequest(null, null);
        return ResponseEntity.ok(lessonWorkflowUseCase.approve(
                lessonId, req, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Reject a lesson in review (ADMIN)")
    @PostMapping("/reject")
    public ResponseEntity<LessonResponse> reject(
            @PathVariable UUID lessonId,
            @Valid @RequestBody LessonWorkflowRequest request) {
        return ResponseEntity.ok(lessonWorkflowUseCase.reject(
                lessonId, request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Resubmit a REJECTED lesson for review (ADMIN/TRAINER)")
    @PostMapping("/resubmit")
    public ResponseEntity<LessonResponse> resubmit(@PathVariable UUID lessonId) {
        return ResponseEntity.ok(lessonWorkflowUseCase.resubmit(
                lessonId, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Unpublish a PUBLISHED lesson (ADMIN)")
    @PostMapping("/unpublish")
    public ResponseEntity<LessonResponse> unpublish(@PathVariable UUID lessonId) {
        return ResponseEntity.ok(lessonWorkflowUseCase.unpublish(
                lessonId, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Republish an UNPUBLISHED lesson (ADMIN)")
    @PostMapping("/republish")
    public ResponseEntity<LessonResponse> republish(@PathVariable UUID lessonId) {
        return ResponseEntity.ok(lessonWorkflowUseCase.republish(
                lessonId, jwtClaimsExtractor.currentPrincipal()));
    }
}
