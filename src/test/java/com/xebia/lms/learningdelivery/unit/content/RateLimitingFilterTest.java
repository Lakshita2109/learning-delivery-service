package com.xebia.lms.learningdelivery.unit.content;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xebia.lms.learningdelivery.config.RateLimitingConfig;
import com.xebia.lms.learningdelivery.interfaces.filter.RateLimitingFilter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.*;

/**
 * Unit tests for {@link RateLimitingFilter}.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("RateLimitingFilter")
class RateLimitingFilterTest {

    @Mock RateLimitingConfig config;
    @Mock HttpServletRequest  request;
    @Mock HttpServletResponse response;
    @Mock FilterChain         filterChain;

    private RateLimitingFilter filter;
    private ObjectMapper       objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        filter = new RateLimitingFilter(
                config,
                new ConcurrentHashMap<>(),
                new ConcurrentHashMap<>(),
                objectMapper);
    }

    @Test
    @DisplayName("passes through when rate limiting is disabled")
    void passThrough_whenDisabled() throws Exception {
        given(config.isEnabled()).willReturn(false);
        given(request.getRequestURI()).willReturn("/api/v1/modules");

        filter.doFilter(request, response, filterChain);

        then(filterChain).should().doFilter(request, response);
        then(response).shouldHaveNoInteractions();
    }

    @Test
    @DisplayName("passes non-API paths (actuator) without rate limiting")
    void passThrough_nonApiPath() throws Exception {
        given(config.isEnabled()).willReturn(true);
        given(request.getRequestURI()).willReturn("/actuator/health");

        filter.doFilter(request, response, filterChain);

        then(filterChain).should().doFilter(request, response);
    }

    @Test
    @DisplayName("passes API request within bucket capacity")
    void passThrough_withinCapacity() throws Exception {
        given(config.isEnabled()).willReturn(true);
        given(request.getRequestURI()).willReturn("/api/v1/lessons");
        given(request.getRemoteAddr()).willReturn("192.168.1.1");
        // Return a bucket with ample capacity
        given(config.newApiBucket()).willReturn(
                com.bucket4j.Bucket.builder()
                        .addLimit(com.bucket4j.Bandwidth.classic(100,
                                com.bucket4j.Refill.greedy(100,
                                        java.time.Duration.ofMinutes(1))))
                        .build());

        filter.doFilter(request, response, filterChain);

        then(filterChain).should().doFilter(request, response);
    }

    @Test
    @DisplayName("resolves client IP from X-Forwarded-For when present")
    void resolveIp_fromXForwardedFor() throws Exception {
        given(config.isEnabled()).willReturn(true);
        given(request.getRequestURI()).willReturn("/api/v1/lessons");
        given(request.getHeader("X-Forwarded-For")).willReturn("203.0.113.5, 10.0.0.1");
        given(config.newApiBucket()).willReturn(
                com.bucket4j.Bucket.builder()
                        .addLimit(com.bucket4j.Bandwidth.classic(100,
                                com.bucket4j.Refill.greedy(100,
                                        java.time.Duration.ofMinutes(1))))
                        .build());

        filter.doFilter(request, response, filterChain);

        // If XFF header is present, getRemoteAddr should NOT be called
        then(request).should(never()).getRemoteAddr();
    }

    @Test
    @DisplayName("returns 429 with Retry-After header when bucket is exhausted")
    void returns429_whenBucketExhausted() throws Exception {
        given(config.isEnabled()).willReturn(true);
        given(request.getRequestURI()).willReturn("/api/v1/lessons");
        given(request.getRemoteAddr()).willReturn("10.0.0.1");
        given(request.getHeader("X-Forwarded-For")).willReturn(null);
        given(request.getHeader("X-Trace-Id")).willReturn("test-trace");

        StringWriter sw = new StringWriter();
        given(response.getWriter()).willReturn(new PrintWriter(sw));

        // Bucket with 0 initial tokens — every request rejected
        given(config.newApiBucket()).willReturn(
                com.bucket4j.Bucket.builder()
                        .addLimit(com.bucket4j.Bandwidth.classic(1,
                                com.bucket4j.Refill.greedy(1,
                                        java.time.Duration.ofHours(1))))
                        .build());

        // Drain the bucket
        com.bucket4j.Bucket bucket = config.newApiBucket();
        bucket.tryConsume(1); // consume the only token

        // Now force the filter's internal bucket to be exhausted by injecting
        // an already-exhausted bucket into the cache via a new filter instance
        // with a pre-populated cache
        Map<String, com.bucket4j.Bucket> apiCache = new ConcurrentHashMap<>();
        apiCache.put("api:10.0.0.1", bucket);

        RateLimitingFilter filterWithExhaustedBucket = new RateLimitingFilter(
                config, apiCache, new ConcurrentHashMap<>(), objectMapper);

        filterWithExhaustedBucket.doFilter(request, response, filterChain);

        then(response).should().setStatus(429);
        then(response).should().setHeader(eq("Retry-After"), anyString());
        then(filterChain).should(never()).doFilter(any(), any());
    }
}
