package com.xebia.lms.learningdelivery.config.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Binds {@code app.aws.*} — region and S3 bucket configuration. No
 * credentials are ever read from configuration; the AWS SDK default
 * credential provider chain (IAM role / environment) is used exclusively,
 * per the "no secrets in config" hardening principle (SDD §2.7).
 */
@ConfigurationProperties(prefix = "app.aws")
public record AwsProperties(String region, @NestedConfigurationProperty S3Properties s3) {

    public record S3Properties(
            String rawBucket,
            String derivedBucket,
            int presignTtlMinutes,
            String endpointOverride
    ) {
    }
}
