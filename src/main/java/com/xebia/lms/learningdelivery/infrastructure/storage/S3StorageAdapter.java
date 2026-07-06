package com.xebia.lms.learningdelivery.infrastructure.storage;

import com.xebia.lms.learningdelivery.application.port.StoragePort;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.time.Duration;

/**
 * AWS S3 implementation of {@link StoragePort}.
 *
 * <p>All media access is via short-lived presigned URLs — raw S3 keys are
 * never returned in any API response (SDD BR-G5).
 *
 * <p><strong>Logging:</strong> this class logs bucket and key values for
 * operational tracing at DEBUG level. It NEVER logs signed URLs because they
 * grant temporary access and must be treated as credentials.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class S3StorageAdapter implements StoragePort {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    @Override
    public String generatePresignedGetUrl(String s3Bucket, String s3Key, Duration ttl) {
        log.debug("Generating presigned GET URL: bucket={} key={} ttl={}", s3Bucket, s3Key, ttl);

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .getObjectRequest(GetObjectRequest.builder()
                        .bucket(s3Bucket)
                        .key(s3Key)
                        .build())
                .build();

        return s3Presigner.presignGetObject(presignRequest)
                          .url()
                          .toString();
    }

    @Override
    public String generatePresignedPutUrl(String s3Bucket, String s3Key,
                                          String contentType, Duration ttl) {
        log.debug("Generating presigned PUT URL: bucket={} key={} contentType={} ttl={}",
                  s3Bucket, s3Key, contentType, ttl);

        PutObjectRequest putRequest = PutObjectRequest.builder()
                .bucket(s3Bucket)
                .key(s3Key)
                .contentType(contentType != null ? contentType : "application/octet-stream")
                .build();

        PutObjectPresignRequest presignRequest = PutObjectPresignRequest.builder()
                .signatureDuration(ttl)
                .putObjectRequest(putRequest)
                .build();

        return s3Presigner.presignPutObject(presignRequest)
                          .url()
                          .toString();
    }

    @Override
    public void deleteObject(String s3Bucket, String s3Key) {
        log.debug("Deleting S3 object: bucket={} key={}", s3Bucket, s3Key);
        s3Client.deleteObject(DeleteObjectRequest.builder()
                .bucket(s3Bucket)
                .key(s3Key)
                .build());
    }

    @Override
    public boolean objectExists(String s3Bucket, String s3Key) {
        try {
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(s3Bucket)
                    .key(s3Key)
                    .build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        }
    }
}
