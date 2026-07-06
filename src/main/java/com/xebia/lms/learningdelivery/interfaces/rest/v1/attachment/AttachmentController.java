package com.xebia.lms.learningdelivery.interfaces.rest.v1.attachment;

import com.xebia.lms.learningdelivery.application.attachment.AttachmentUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.common.PageResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateAttachmentRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.PresignUploadRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.AttachmentResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.response.PresignedUploadResponse;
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
 * REST controller for lesson attachments.
 */
@RestController
@RequestMapping(AppConstants.API_V1 + "/lessons/{lessonId}/attachments")
@RequiredArgsConstructor
@Tag(name = "Attachments", description = "Lesson attachment management and download")
public class AttachmentController {

    private final AttachmentUseCase attachmentUseCase;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    @Operation(summary = "Get a presigned S3 PUT URL for uploading an attachment (ADMIN/TRAINER)")
    @PostMapping("/presign-upload")
    public ResponseEntity<PresignedUploadResponse> presignUpload(
            @PathVariable UUID lessonId,
            @Valid @RequestBody PresignUploadRequest request) {
        return ResponseEntity.ok(attachmentUseCase.presignUpload(
                lessonId, request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Register a new attachment after S3 upload (ADMIN/TRAINER)")
    @PostMapping
    public ResponseEntity<AttachmentResponse> register(
            @PathVariable UUID lessonId,
            @Valid @RequestBody CreateAttachmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                attachmentUseCase.register(lessonId, request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "List attachments for a lesson (with presigned URLs)")
    @GetMapping
    public ResponseEntity<PageResponse<AttachmentResponse>> list(
            @PathVariable UUID lessonId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int clampedSize = Math.min(size, AppConstants.MAX_PAGE_SIZE);
        return ResponseEntity.ok(PageResponse.from(
                attachmentUseCase.listByLesson(lessonId,
                        PageRequest.of(page, clampedSize, Sort.by("displayOrder"))),
                a -> a));
    }

    @Operation(summary = "Get a single attachment with a presigned GET URL")
    @GetMapping("/{attachmentId}")
    public ResponseEntity<AttachmentResponse> getById(@PathVariable UUID attachmentId,
                                                      @PathVariable UUID lessonId) {
        return ResponseEntity.ok(attachmentUseCase.getById(attachmentId));
    }

    @Operation(summary = "Delete an attachment (ADMIN/TRAINER)")
    @DeleteMapping("/{attachmentId}")
    public ResponseEntity<Void> delete(@PathVariable UUID lessonId,
                                       @PathVariable UUID attachmentId) {
        attachmentUseCase.delete(attachmentId, jwtClaimsExtractor.currentPrincipal());
        return ResponseEntity.noContent().build();
    }
}
