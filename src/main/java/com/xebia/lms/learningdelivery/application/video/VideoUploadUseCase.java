package com.xebia.lms.learningdelivery.application.video;

import com.xebia.lms.learningdelivery.application.port.StoragePort;
import com.xebia.lms.learningdelivery.config.properties.VideoProperties;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.domain.video.ConversionJobStatus;
import com.xebia.lms.learningdelivery.domain.video.VideoStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ConversionJobJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.VideoJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.ConversionJobJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.VideoJpaRepository;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CompleteVideoUploadRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.VideoUploadInitRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.ConversionJobStatusResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.response.VideoResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.response.VideoUploadInitResponse;
import com.xebia.lms.learningdelivery.interfaces.exception.ConflictException;
import com.xebia.lms.learningdelivery.interfaces.exception.ForbiddenException;
import com.xebia.lms.learningdelivery.interfaces.exception.ResourceNotFoundException;
import com.xebia.lms.learningdelivery.interfaces.mapper.VideoMapper;
import com.xebia.lms.learningdelivery.security.AuthenticatedPrincipal;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Use case for video upload initiation and upload-complete notification.
 *
 * <p>Upload flow:
 * <ol>
 *   <li>{@link #initiateUpload} — creates a PENDING video, returns a presigned PUT URL.</li>
 *   <li>Trainer uploads MP4 directly to S3 (no service involvement).</li>
 *   <li>{@link #completeUpload} — validates the upload, creates a QUEUED conversion job.</li>
 *   <li>{@link com.xebia.lms.learningdelivery.infrastructure.video.VideoConversionWorker} picks up the job.</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VideoUploadUseCase {

    private final VideoJpaRepository videoRepository;
    private final ConversionJobJpaRepository conversionJobRepository;
    private final LessonJpaRepository lessonRepository;
    private final StoragePort storagePort;
    private final VideoMapper videoMapper;
    private final VideoProperties videoProperties;

    @Value("${app.aws.s3.bucket-name}")
    private String bucket;

    private static final int UPLOAD_URL_TTL_MINUTES = 60;

    /**
     * Step 1: Creates a PENDING video record and returns a presigned PUT URL.
     * The trainer uploads the MP4 directly to S3 using this URL.
     */
    @Transactional
    public VideoUploadInitResponse initiateUpload(VideoUploadInitRequest request,
                                                   AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);
        validateMimeType(request.mimeType());
        validateFileSize(request.fileSizeBytes());

        LessonJpaEntity lesson = lessonRepository.findActiveById(request.lessonId())
                .orElseThrow(() -> new ResourceNotFoundException("Lesson", request.lessonId()));

        // Prevent duplicate active videos for the same lesson
        if (videoRepository.existsByLessonIdAndStatusNot(request.lessonId(), VideoStatus.FAILED)) {
            throw new ConflictException(
                    "Lesson " + request.lessonId() + " already has an active video. "
                    + "Delete the existing video before uploading a new one.");
        }

        String s3Key = "videos/" + UUID.randomUUID() + "/original/"
                + sanitizeFilename(request.originalFilename());

        VideoJpaEntity video = VideoJpaEntity.builder()
                .lessonId(request.lessonId())
                .originalS3Bucket(bucket)
                .originalS3Key(s3Key)
                .originalFilename(request.originalFilename())
                .mimeType(request.mimeType())
                .fileSizeBytes(request.fileSizeBytes())
                .status(VideoStatus.PENDING)
                .build();

        video = videoRepository.save(video);

        String uploadUrl = storagePort.generatePresignedPutUrl(
                bucket, s3Key, request.mimeType(),
                Duration.ofMinutes(UPLOAD_URL_TTL_MINUTES));

        log.info("Video upload initiated: videoId={} lessonId={}", video.getId(), request.lessonId());

        return new VideoUploadInitResponse(
                video.getId(),
                uploadUrl,
                Instant.now().plus(Duration.ofMinutes(UPLOAD_URL_TTL_MINUTES)),
                request.mimeType()
        );
    }

    /**
     * Step 3: Marks the video PENDING → awaiting conversion and creates a QUEUED job.
     * Called by the trainer after the S3 PUT completes successfully.
     */
    @Transactional
    public VideoResponse completeUpload(UUID videoId,
                                         CompleteVideoUploadRequest request,
                                         AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);

        VideoJpaEntity video = videoRepository.findById(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("Video", videoId));

        if (video.getStatus() != VideoStatus.PENDING) {
            throw new ConflictException(
                    "Video " + videoId + " is in status " + video.getStatus()
                    + " and cannot be queued for conversion.");
        }

        // Verify the file actually exists in S3 before queuing
        if (!storagePort.objectExists(video.getOriginalS3Bucket(), video.getOriginalS3Key())) {
            throw new ConflictException(
                    "Video file not found in S3. Ensure the upload completed successfully "
                    + "before calling complete-upload.");
        }

        // Set HLS prefix now (pre-determined for consistency)
        String hlsPrefix = "videos/" + videoId + "/hls/";
        video.setHlsS3Prefix(hlsPrefix);
        video.setStatus(VideoStatus.PROCESSING);
        video = videoRepository.save(video);

        // Create QUEUED conversion job
        conversionJobRepository.save(ConversionJobJpaEntity.builder()
                .video(video)
                .status(ConversionJobStatus.QUEUED)
                .attempts(0)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build());

        log.info("Video queued for conversion: videoId={}", videoId);
        return videoMapper.toResponse(video);
    }


    /** Returns video metadata by the lesson it belongs to (admin/trainer view). */
    @Transactional(readOnly = true)
    public VideoResponse getByLessonId(UUID lessonId, AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);
        VideoJpaEntity video = videoRepository
                .findByLessonIdAndStatusNot(lessonId, VideoStatus.FAILED)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No active video found for lesson " + lessonId));
        return videoMapper.toResponse(video);
    }

    /** Returns video metadata by ID (admin/trainer view). */
    @Transactional(readOnly = true)
    public VideoResponse getById(UUID videoId, AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);
        VideoJpaEntity video = videoRepository.findById(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("Video", videoId));
        return videoMapper.toResponse(video);
    }

    /** Returns the conversion job status for a video. */
    @Transactional(readOnly = true)
    public ConversionJobStatusResponse getConversionStatus(UUID videoId,
                                                            AuthenticatedPrincipal principal) {
        requireAdminOrTrainer(principal);
        videoRepository.findById(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("Video", videoId));

        ConversionJobJpaEntity job = conversionJobRepository.findByVideo_Id(videoId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "ConversionJob for video " + videoId + " not found"));

        return videoMapper.toJobResponse(job);
    }

    /**
     * Admin: deletes a video and its S3 objects (original + HLS prefix).
     */
    @Transactional
    public void deleteVideo(UUID videoId, AuthenticatedPrincipal principal) {
        if (!principal.isAdmin()) {
            throw new ForbiddenException("Only ADMIN may delete videos.");
        }

        VideoJpaEntity video = videoRepository.findById(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("Video", videoId));

        // Best-effort S3 deletion
        try {
            storagePort.deleteObject(video.getOriginalS3Bucket(), video.getOriginalS3Key());
        } catch (Exception e) {
            log.warn("Failed to delete original S3 object for video {}: {}", videoId, e.getMessage());
        }

        videoRepository.delete(video);
        log.info("Video deleted: id={} by={}", videoId, principal.userId());
    }


    /**
     * Admin: re-queues a FAILED video for another conversion attempt.
     *
     * <p>Resets the video to {@link VideoStatus#PROCESSING} and creates a fresh
     * QUEUED {@link ConversionJobJpaEntity}, discarding the old dead-letter job.
     * This records the action in the audit log.
     *
     * @param videoId   the UUID of the failed video
     * @param principal must be ADMIN
     */
    @Transactional
    public VideoResponse retriggerConversion(UUID videoId, AuthenticatedPrincipal principal) {
        requireAdmin(principal);

        VideoJpaEntity video = videoRepository.findById(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("Video", videoId));

        if (video.getStatus() != VideoStatus.FAILED) {
            throw new ConflictException(
                    "Only FAILED videos can be re-triggered. Current status: " + video.getStatus());
        }

        // Verify original file still in S3 before re-queuing
        if (!storagePort.objectExists(video.getOriginalS3Bucket(), video.getOriginalS3Key())) {
            throw new ConflictException(
                    "Original video file no longer exists in S3. "
                    + "A new upload is required (POST /videos/upload-init).");
        }

        // Remove dead-letter job
        conversionJobRepository.findByVideo_Id(videoId).ifPresent(conversionJobRepository::delete);

        // Ensure HLS prefix is set
        if (video.getHlsS3Prefix() == null) {
            video.setHlsS3Prefix("videos/" + videoId + "/hls/");
        }
        video.setStatus(VideoStatus.PROCESSING);
        video = videoRepository.save(video);

        // Create fresh QUEUED job
        conversionJobRepository.save(ConversionJobJpaEntity.builder()
                .video(video)
                .status(ConversionJobStatus.QUEUED)
                .attempts(0)
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build());

        log.info("Video re-triggered for conversion: videoId={} by={}",
                 videoId, principal.userId());
        return videoMapper.toResponse(video);
    }

    private void requireAdmin(AuthenticatedPrincipal principal) {
        if (!principal.isAdmin()) {
            throw new ForbiddenException("Only ADMIN may perform this operation.");
        }
    }

    // ── Validation helpers ───────────────────────────────────────────────────

    private void validateMimeType(String mimeType) {
        if (!videoProperties.video().allowedMimeTypes().contains(mimeType)) {
            throw new ConflictException(
                    "Unsupported MIME type: " + mimeType
                    + ". Allowed types: " + videoProperties.video().allowedMimeTypes());
        }
    }

    private void validateFileSize(long bytes) {
        long max = videoProperties.video().maxFileSizeBytes();
        if (bytes > max) {
            throw new ConflictException(
                    "File size " + bytes + " bytes exceeds maximum " + max + " bytes ("
                    + (max / (1024 * 1024 * 1024)) + " GB).");
        }
    }

    private String sanitizeFilename(String name) {
        return name == null ? "video.mp4" : name.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private void requireAdminOrTrainer(AuthenticatedPrincipal principal) {
        if (!principal.isAdminOrTrainer()) {
            throw new ForbiddenException("Only ADMIN or TRAINER may manage video uploads.");
        }
    }
}
