package com.xebia.lms.learningdelivery.util;

import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Centralises the S3 object key naming convention for this service.
 *
 * <p>All keys follow a structured prefix to enable IAM policy scoping
 * and cost-allocation tagging by prefix.
 *
 * <pre>
 * attachments/{lessonId}/{UUID}_{fileName}
 * </pre>
 */
@Component
public class S3KeyConvention {

    private static final String ATTACHMENT_PREFIX = "attachments/";

    /**
     * Builds an S3 key for a lesson attachment.
     *
     * @param lessonId the parent lesson UUID
     * @param fileName the original file name (used as a suffix for readability)
     * @return e.g. "attachments/3fa85f64-.../7c9e6679-..._slides.pdf"
     */
    public String attachmentKey(UUID lessonId, String fileName) {
        String sanitised = fileName == null ? "file"
                : fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
        return ATTACHMENT_PREFIX + lessonId + "/" + UUID.randomUUID() + "_" + sanitised;
    }
}
