package com.xebia.lms.learningdelivery.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.Refill;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bucket4j-based rate limiting configuration.
 *
 * <p>Uses per-IP in-memory token buckets ({@link ConcurrentHashMap}).
 * For true distributed rate limiting across multiple pods, replace the
 * map-backed {@link com.bucket4j.Bucket} instances with a Bucket4j
 * {@code ProxyManager} backed by the Redis connection factory.
 *
 * <p>Two rate limit tiers are configured:
 * <ul>
 *   <li><strong>API tier</strong> — general API endpoints: {@code app.rate-limiting.api.*}</li>
 *   <li><strong>Streaming tier</strong> — HLS streaming endpoints: {@code app.rate-limiting.streaming.*}</li>
 * </ul>
 */
@Configuration
public class RateLimitingConfig {

    @Value("${app.rate-limiting.api.capacity:300}")
    private long apiCapacity;

    @Value("${app.rate-limiting.api.refill-tokens:300}")
    private long apiRefillTokens;

    @Value("${app.rate-limiting.api.refill-seconds:60}")
    private long apiRefillSeconds;

    @Value("${app.rate-limiting.streaming.capacity:30}")
    private long streamingCapacity;

    @Value("${app.rate-limiting.streaming.refill-tokens:30}")
    private long streamingRefillSeconds;

    @Value("${app.rate-limiting.streaming.refill-seconds:60}")
    private long streamingRefillTokens;

    @Value("${app.rate-limiting.enabled:true}")
    private boolean rateLimitingEnabled;

    /**
     * Thread-safe map of per-IP API rate limit buckets.
     * Keys are client IP addresses.
     */
    @Bean("apiBucketCache")
    public Map<String, Bucket> apiBucketCache() {
        return new ConcurrentHashMap<>();
    }

    /**
     * Thread-safe map of per-IP streaming rate limit buckets.
     */
    @Bean("streamingBucketCache")
    public Map<String, Bucket> streamingBucketCache() {
        return new ConcurrentHashMap<>();
    }

    /** Creates a new Bucket4j bucket for the general API tier. */
    public Bucket newApiBucket() {
        return Bucket.builder()
                .addLimit(Bandwidth.classic(apiCapacity,
                        Refill.greedy(apiRefillTokens, Duration.ofSeconds(apiRefillSeconds))))
                .build();
    }

    /** Creates a new Bucket4j bucket for the streaming tier. */
    public Bucket newStreamingBucket() {
        return Bucket.builder()
                .addLimit(Bandwidth.classic(streamingCapacity,
                        Refill.greedy(streamingRefillTokens, Duration.ofSeconds(streamingRefillSeconds))))
                .build();
    }

    public boolean isEnabled() {
        return rateLimitingEnabled;
    }
}
