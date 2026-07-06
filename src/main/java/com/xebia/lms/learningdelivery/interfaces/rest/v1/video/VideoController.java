package com.xebia.lms.learningdelivery.interfaces.rest.v1.video;

import com.xebia.lms.learningdelivery.application.video.VideoUploadUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CompleteVideoUploadRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.VideoUploadInitRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.ConversionJobStatusResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.response.VideoResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.response.VideoUploadInitResponse;
import com.xebia.lms.learningdelivery.security.JwtClaimsExtractor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * REST controller for video upload and conversion management.
 *
 * <p>Upload flow:
 * <ol>
 *   <li>{@code POST /api/v1/videos/upload-init} — obtain presigned PUT URL</li>
 *   <li>Trainer uploads MP4 directly to S3 via {@code HTTP PUT} to the returned URL</li>
 *   <li>{@code POST /api/v1/videos/{videoId}/complete-upload} — trigger FFmpeg conversion</li>
 *   <li>{@code GET /api/v1/videos/{videoId}/conversion-status} — poll until READY</li>
 * </ol>
 */
@RestController
@RequestMapping(AppConstants.API_V1 + "/videos")
@RequiredArgsConstructor
@Tag(name = "Video Upload", description = "Video upload initiation and conversion lifecycle (TRAINER/ADMIN)")
public class VideoController {

    private final VideoUploadUseCase videoUploadUseCase;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    @Operation(
            summary = "Initiate a video upload for a lesson (TRAINER/ADMIN)",
            description = "Returns a presigned S3 PUT URL. Upload the MP4 directly to S3 "
                    + "using HTTP PUT, then call /complete-upload."
    )
    @PostMapping("/upload-init")
    public ResponseEntity<VideoUploadInitResponse> initiateUpload(
            @Valid @RequestBody VideoUploadInitRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(videoUploadUseCase.initiateUpload(
                        request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(
            summary = "Complete video upload and queue for FFmpeg conversion (TRAINER/ADMIN)",
            description = "Call this after the S3 PUT completes. The service validates the "
                    + "upload exists in S3 and queues an FFmpeg conversion job."
    )
    @PostMapping("/{videoId}/complete-upload")
    public ResponseEntity<VideoResponse> completeUpload(
            @PathVariable UUID videoId,
            @RequestBody(required = false) CompleteVideoUploadRequest request) {
        CompleteVideoUploadRequest req = request != null ? request : new CompleteVideoUploadRequest();
        return ResponseEntity.accepted()
                .body(videoUploadUseCase.completeUpload(
                        videoId, req, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Get video metadata by ID (TRAINER/ADMIN)")
    @GetMapping("/{videoId}")
    public ResponseEntity<VideoResponse> getById(@PathVariable UUID videoId) {
        return ResponseEntity.ok(
                videoUploadUseCase.getById(videoId, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(
            summary = "Get FFmpeg conversion job status (TRAINER/ADMIN)",
            description = "Poll this endpoint after complete-upload to track conversion progress. "
                    + "Learners may start streaming once status becomes READY."
    )
    @GetMapping("/{videoId}/conversion-status")
    public ResponseEntity<ConversionJobStatusResponse> conversionStatus(
            @PathVariable UUID videoId) {
        return ResponseEntity.ok(
                videoUploadUseCase.getConversionStatus(
                        videoId, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Delete a video and its S3 content (ADMIN only)")
    @DeleteMapping("/{videoId}")
    public ResponseEntity<Void> delete(@PathVariable UUID videoId) {
        videoUploadUseCase.deleteVideo(videoId, jwtClaimsExtractor.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "Get video metadata by lesson ID (TRAINER/ADMIN)",
            description = "Returns the video currently linked to a lesson. "
                    + "Status READY means streaming is available."
    )
    @GetMapping("/by-lesson/{lessonId}")
    public ResponseEntity<VideoResponse> getByLessonId(@PathVariable UUID lessonId) {
        return ResponseEntity.ok(
                videoUploadUseCase.getByLessonId(lessonId,
                        jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(
            summary = "Re-trigger conversion for a FAILED video (ADMIN only)",
            description = "Resets a FAILED video to PROCESSING and creates a new QUEUED "
                    + "conversion job. Only applicable when status is FAILED. "
                    + "Requires the original MP4 to still be present in S3."
    )
    @PostMapping("/{videoId}/retrigger-conversion")
    public ResponseEntity<VideoResponse> retriggerConversion(@PathVariable UUID videoId) {
        return ResponseEntity.accepted()
                .body(videoUploadUseCase.retriggerConversion(
                        videoId, jwtClaimsExtractor.currentPrincipal()));
    }

}
