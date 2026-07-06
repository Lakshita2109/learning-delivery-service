package com.xebia.lms.learningdelivery.application.attachment;

import com.xebia.lms.learningdelivery.application.port.StoragePort;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.AttachmentJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.AttachmentJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateAttachmentRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.PresignUploadRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.AttachmentResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.response.PresignedUploadResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.AttachmentMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import com.xebia.lms.learningdelivery.util.S3KeyConvention;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;

/**
 * Use case for lesson attachment management.
 *
 * <p>Upload flow:
 * <ol>
 *   <li>Client calls {@code POST /lessons/{id}/attachments/presign-upload} to get a
 *       presigned PUT URL and an S3 key.</li>
 *   <li>Client uploads the file directly to S3 using HTTP PUT.</li>
 *   <li>Client calls {@code POST /lessons/{id}/attachments} with the S3 key
 *       and metadata to register the attachment.</li>
 * </ol>
 *
 * <p>Download: every GET returns a fresh presigned GET URL. The raw S3 key
 * is never returned to the client (SDD BR-G5).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AttachmentUseCase {

    private final AttachmentJpaRepository attachmentRepository;
    private final LessonJpaRepository lessonRepository;
    private final StoragePort storagePort;
    private final AttachmentMapper attachmentMapper;
    private final S3KeyConvention s3KeyConvention;

    @Value("${app.aws.s3.bucket-name}")
    private String bucketName;

    @Value("${app.aws.s3.presigned-url-ttl-minutes:10}")
    private int presignedUrlTtlMinutes;

    @Value("${app.aws.s3.attachment-prefix:attachments/}")
    private String attachmentPrefix;

    /**
     * Generates a presigned PUT URL for direct client-to-S3 upload.
     */
    public PresignedUploadResponse presignUpload(UUID lessonId,
                                                 PresignUploadRequest request,
                                                 AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);
        requireLessonExists(lessonId);

        String s3Key = s3KeyConvention.attachmentKey(lessonId, request.fileName());
        Duration ttl = Duration.ofMinutes(presignedUrlTtlMinutes);

        String uploadUrl = storagePort.generatePresignedPutUrl(
                bucketName, s3Key, request.mimeType(), ttl);

        log.debug("Generated upload presign URL for lesson={}", lessonId);

        return new PresignedUploadResponse(uploadUrl, s3Key, presignedUrlTtlMinutes);
    }

    /**
     * Registers attachment metadata after the file has been uploaded to S3.
     */
    @Transactional
    public AttachmentResponse register(UUID lessonId, CreateAttachmentRequest request,
                                       AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        LessonJpaEntity lesson = lessonRepository.findActiveById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson", lessonId));

        AttachmentJpaEntity attachment = AttachmentJpaEntity.builder()
                .lesson(lesson)
                .type(request.type())
                .title(request.title())
                .s3Bucket(bucketName)
                .s3Key(request.s3Key())
                .fileSizeBytes(request.fileSizeBytes())
                .mimeType(request.mimeType())
                .displayOrder(request.displayOrder() != null ? request.displayOrder() : 0)
                .build();

        attachment = attachmentRepository.save(attachment);
        log.info("Attachment registered: id={} lessonId={} type={}", attachment.getId(), lessonId, request.type());

        String presignedUrl = generatePresignedUrl(attachment);
        return attachmentMapper.toResponse(attachment, presignedUrl);
    }

    /**
     * Lists all attachments for a lesson, each with a fresh presigned URL.
     */
    @Transactional(readOnly = true)
    public Page<AttachmentResponse> listByLesson(UUID lessonId, Pageable pageable) {
        return attachmentRepository.findActiveByLessonId(lessonId, pageable)
                .map(a -> attachmentMapper.toResponse(a, generatePresignedUrl(a)));
    }

    /**
     * Returns a single attachment with a fresh presigned URL.
     */
    @Transactional(readOnly = true)
    public AttachmentResponse getById(UUID attachmentId) {
        AttachmentJpaEntity attachment = attachmentRepository.findActiveById(attachmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", attachmentId));
        return attachmentMapper.toResponse(attachment, generatePresignedUrl(attachment));
    }

    /**
     * Soft-deletes an attachment and removes the S3 object.
     */
    @Transactional
    public void delete(UUID attachmentId, AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        AttachmentJpaEntity attachment = attachmentRepository.findActiveById(attachmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Attachment", attachmentId));

        attachment.softDelete();
        attachmentRepository.save(attachment);

        // Best-effort S3 deletion — failure is logged but does not fail the transaction
        try {
            storagePort.deleteObject(attachment.getS3Bucket(), attachment.getS3Key());
        } catch (Exception e) {
            log.warn("Failed to delete S3 object for attachment {}: {}", attachmentId, e.getMessage());
        }

        log.info("Attachment deleted: id={} by={}", attachmentId, principal.userId());
    }

    private String generatePresignedUrl(AttachmentJpaEntity attachment) {
        return storagePort.generatePresignedGetUrl(
                attachment.getS3Bucket(),
                attachment.getS3Key(),
                Duration.ofMinutes(presignedUrlTtlMinutes));
    }

    private void requireLessonExists(UUID lessonId) {
        if (!lessonRepository.findActiveById(lessonId).isPresent()) {
            throw new ResourceNotFoundException("Lesson", lessonId);
        }
    }

    private void requireAdminOrTrainer(AuthenticatedPrincipal principal) {
        if (!principal.isAdminOrTrainer()) {
            throw new ForbiddenException("Only ADMIN or TRAINER may manage attachments.");
        }
    }
}
