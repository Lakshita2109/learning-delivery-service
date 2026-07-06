package com.xebia.lms.learningdelivery.interfaces.rest.v1.progress;

import com.xebia.lms.learningdelivery.application.progress.ProgressTrackingUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.request.ProgressPingRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.ProgressSummaryResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.response.WatchProgressResponse;
import com.xebia.lms.learningdelivery.security.JwtClaimsExtractor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * REST controller for learner progress tracking.
 */
@RestController
@RequestMapping(AppConstants.API_V1)
@RequiredArgsConstructor
@Tag(name = "Progress", description = "Learner progress tracking and completion")
public class ProgressController {

    private final ProgressTrackingUseCase progressTrackingUseCase;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    @Operation(summary = "Submit a progress ping for a lesson (LEARNER)")
    @PostMapping("/lessons/{lessonId}/progress")
    public ResponseEntity<WatchProgressResponse> ping(
            @PathVariable UUID lessonId,
            @Valid @RequestBody ProgressPingRequest request) {
        return ResponseEntity.ok(progressTrackingUseCase.ping(
                lessonId, request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Get progress summary for the current learner in a course (LEARNER)")
    @GetMapping("/courses/{courseReferenceId}/progress")
    public ResponseEntity<ProgressSummaryResponse> summary(
            @PathVariable UUID courseReferenceId) {
        return ResponseEntity.ok(progressTrackingUseCase.summary(
                courseReferenceId, jwtClaimsExtractor.currentPrincipal()));
    }
}
