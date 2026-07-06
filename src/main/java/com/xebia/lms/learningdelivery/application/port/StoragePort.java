package com.xebia.lms.learningdelivery.application.port;

import java.time.Duration;

/**
 * Output port for AWS S3 storage operations.
 * Implemented by {@link com.xebia.lms.learningdelivery.infrastructure.storage.S3StorageAdapter}.
 *
 * <p>Presigned URLs are generated fresh for every request with a short TTL.
 * They are NEVER stored in the database (SDD BR-G5).
 */
public interface StoragePort {

    /**
     * Generates a short-lived presigned GET URL for a private S3 object.
     *
     * @param s3Bucket  The S3 bucket name
     * @param s3Key     The S3 object key
     * @param ttl       URL validity duration
     * @return          A presigned URL string
     */
    String generatePresignedGetUrl(String s3Bucket, String s3Key, Duration ttl);

    /**
     * Generates a presigned PUT URL that allows a client to upload directly to S3.
     *
     * @param s3Bucket    The target S3 bucket
     * @param s3Key       The target S3 object key
     * @param contentType Expected MIME type of the upload
     * @param ttl         URL validity duration
     * @return            A presigned PUT URL string
     */
    String generatePresignedPutUrl(String s3Bucket, String s3Key, String contentType, Duration ttl);

    /**
     * Deletes an S3 object.
     *
     * @param s3Bucket The S3 bucket name
     * @param s3Key    The S3 object key
     */
    void deleteObject(String s3Bucket, String s3Key);

    /**
     * Checks whether an S3 object exists.
     *
     * @param s3Bucket The S3 bucket name
     * @param s3Key    The S3 object key
     * @return true if the object exists
     */
    boolean objectExists(String s3Bucket, String s3Key);
}
