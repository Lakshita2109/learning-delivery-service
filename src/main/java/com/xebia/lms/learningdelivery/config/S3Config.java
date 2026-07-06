package com.xebia.lms.learningdelivery.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.net.URI;

/**
 * AWS S3 configuration.
 *
 * <p>In production, authentication is handled by the EC2/ECS instance role
 * (IAM Role — no access key or secret key is configured).
 * In dev/test, explicit credentials can be provided for LocalStack.
 *
 * <p>Never logs AWS credentials or signed URLs (SDD logging strategy).
 */
@Configuration
public class S3Config {

    @Value("${app.aws.region}")
    private String region;

    @Value("${app.aws.credentials.access-key:}")
    private String accessKey;

    @Value("${app.aws.credentials.secret-key:}")
    private String secretKey;

    @Value("${app.aws.s3.endpoint-override:}")
    private String endpointOverride;

    @Bean
    public S3Client s3Client() {
        var builder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider());

        if (StringUtils.hasText(endpointOverride)) {
            // Used for LocalStack in dev
            builder.endpointOverride(URI.create(endpointOverride))
                   .forcePathStyle(true);
        }

        return builder.build();
    }

    @Bean
    public S3Presigner s3Presigner() {
        var builder = S3Presigner.builder()
                .region(Region.of(region))
                .credentialsProvider(credentialsProvider());

        if (StringUtils.hasText(endpointOverride)) {
            builder.endpointOverride(URI.create(endpointOverride));
        }

        return builder.build();
    }

    private AwsCredentialsProvider credentialsProvider() {
        if (StringUtils.hasText(accessKey) && StringUtils.hasText(secretKey)) {
            // Explicit credentials — for LocalStack / CI
            return StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(accessKey, secretKey));
        }
        // Default chain: Instance Profile → Environment → etc.
        return DefaultCredentialsProvider.create();
    }
}
