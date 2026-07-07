package com.xebia.lms.learningdelivery.infrastructure.video;

import com.xebia.lms.learningdelivery.application.port.StoragePort;
import com.xebia.lms.learningdelivery.config.properties.VideoProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FileUtils;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Orchestrates the full HLS packaging pipeline for a single video:
 * <ol>
 *   <li>Creates a temp directory under {@code app.video.temp-dir}.</li>
 *   <li>Generates a presigned GET URL for the original MP4 in S3 — FFmpeg reads
 *       the source directly over HTTP, no local download.</li>
 *   <li>Invokes FFmpeg to generate multi-bitrate HLS.</li>
 *   <li>Uploads all HLS files to S3 under the video's HLS prefix.</li>
 *   <li>Cleans up the temp directory.</li>
 * </ol>
 *
 * <p>This class is not a Spring {@code @Transactional} component — database state
 * is managed by the caller ({@link VideoConversionWorker}).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HlsPackager {

    private final S3Client s3Client;
    private final StoragePort storagePort;
    private final FFmpegExecutor ffmpegExecutor;
    private final FFmpegCommandBuilder commandBuilder;
    private final VideoProperties videoProperties;

    /**
     * Packages a video into HLS and uploads to S3.
     *
     * @param videoId        UUID string identifying this video (used as directory name)
     * @param sourceBucket   S3 bucket containing the original MP4
     * @param sourceKey      S3 key of the original MP4
     * @param hlsBucket      S3 bucket for the HLS output
     * @param hlsPrefix      S3 key prefix for HLS files, e.g. {@code videos/{id}/hls/}
     * @return               list of S3 keys of all uploaded HLS files
     * @throws HlsPackagingException on any error; temp dir is always cleaned up
     */
    public PackagingResult packageVideo(String videoId,
                                        String sourceBucket, String sourceKey,
                                        String hlsBucket, String hlsPrefix) {
        Path tempRoot = Path.of(videoProperties.video().tempDir(), videoId);
        Path hlsOutputDir = tempRoot.resolve("hls");

        try {
            // 1. Create temp directories
            Files.createDirectories(hlsOutputDir);

            // 2. Generate a presigned GET URL for the source MP4 — FFmpeg streams
            // directly from S3 over HTTP, no local input file is downloaded.
            log.info("HlsPackager: generating presigned source URL for s3://{}/{}", sourceBucket, sourceKey);
            String inputUrl = storagePort.generatePresignedGetUrl(
                    sourceBucket, sourceKey,
                    Duration.ofSeconds(videoProperties.ffmpeg().timeoutSeconds()));

            // 3. Create per-resolution subdirectories (FFmpeg needs them pre-existing)
            for (VideoProperties.ResolutionProfile p : videoProperties.video().hls().resolutions()) {
                Files.createDirectories(hlsOutputDir.resolve(p.label().toLowerCase()));
            }

            // 4. Run FFmpeg (reads the source directly from the presigned URL)
            log.info("HlsPackager: starting FFmpeg conversion videoId={}", videoId);
            List<String> ffmpegCmd = commandBuilder.buildHlsCommand(inputUrl, hlsOutputDir);
            ffmpegExecutor.execute(ffmpegCmd, tempRoot);
            log.info("HlsPackager: FFmpeg completed videoId={}", videoId);

            // 5. Upload all HLS files to S3
            List<String> uploadedKeys = new ArrayList<>();
            uploadDirectory(hlsOutputDir, hlsBucket, hlsPrefix, uploadedKeys);
            log.info("HlsPackager: uploaded {} HLS files to s3://{}/{}", uploadedKeys.size(), hlsBucket, hlsPrefix);

            return new PackagingResult(uploadedKeys);

        } catch (IOException e) {
            throw new HlsPackagingException("IO error during HLS packaging for video " + videoId, e);
        } catch (FFmpegExecutor.FFmpegException e) {
            throw new HlsPackagingException("FFmpeg failed for video " + videoId + ": " + e.getMessage(), e);
        } finally {
            // 6. Always clean up temp directory
            cleanupQuietly(tempRoot);
        }
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private void uploadDirectory(Path dir, String bucket, String prefix,
                                  List<String> uploadedKeys) throws IOException {
        try (var walk = Files.walk(dir)) {
            walk.filter(Files::isRegularFile).forEach(file -> {
                String relativePath = dir.relativize(file).toString()
                        .replace('\\', '/');
                String s3Key = prefix + relativePath;

                String contentType = guessContentType(file.getFileName().toString());

                s3Client.putObject(
                        PutObjectRequest.builder()
                                .bucket(bucket)
                                .key(s3Key)
                                .contentType(contentType)
                                .build(),
                        RequestBody.fromFile(file)
                );
                uploadedKeys.add(s3Key);
                log.debug("Uploaded HLS file: s3://{}/{}", bucket, s3Key);
            });
        }
    }

    private String guessContentType(String filename) {
        if (filename.endsWith(".m3u8")) return "application/vnd.apple.mpegurl";
        if (filename.endsWith(".ts"))   return "video/MP2T";
        return "application/octet-stream";
    }

    private void cleanupQuietly(Path dir) {
        try {
            FileUtils.deleteDirectory(dir.toFile());
            log.debug("Cleaned up temp directory: {}", dir);
        } catch (IOException e) {
            log.warn("Failed to clean up temp directory {}: {}", dir, e.getMessage());
        }
    }

    // ── Result / Exception types ─────────────────────────────────────────────

    /**
     * Holds the S3 keys of all HLS files uploaded during packaging.
     */
    public record PackagingResult(List<String> uploadedS3Keys) {}

    /**
     * Thrown when any step of the HLS packaging pipeline fails.
     */
    public static class HlsPackagingException extends RuntimeException {
        public HlsPackagingException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
