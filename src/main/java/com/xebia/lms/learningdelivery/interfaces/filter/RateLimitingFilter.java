package com.xebia.lms.learningdelivery.interfaces.filter;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xebia.lms.learningdelivery.config.RateLimitingConfig;
import com.xebia.lms.learningdelivery.interfaces.dto.common.ErrorResponse;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Servlet filter that enforces per-IP rate limiting using Bucket4j token buckets.
 *
 * <p>Two tiers:
 * <ul>
 *   <li><strong>Streaming</strong> ({@code /api/v1/stream/**}) — tighter limit
 *       (default 30 req/min) to prevent HLS playlist abuse.</li>
 *   <li><strong>API</strong> (all other {@code /api/v1/**}) — relaxed limit
 *       (default 300 req/min) for normal API usage.</li>
 * </ul>
 *
 * <p>On limit breach: returns {@code 429 Too Many Requests} with:
 * <ul>
 *   <li>Platform error envelope ({@link ErrorResponse})</li>
 *   <li>{@code Retry-After} header (seconds until the bucket refills)</li>
 *   <li>{@code X-Rate-Limit-Remaining} header</li>
 * </ul>
 *
 * <p>Client IP is determined from {@code X-Forwarded-For} (set by the API Gateway
 * / load balancer) with a fallback to {@link HttpServletRequest#getRemoteAddr()}.
 */
@Slf4j
@Component
@Order(-80)
@RequiredArgsConstructor
public class RateLimitingFilter implements Filter {

    private static final String STREAMING_PREFIX = "/api/v1/stream/";
    private static final String API_PREFIX       = "/api/v1/";

    private final RateLimitingConfig config;
    private final Map<String, Bucket> apiBucketCache;
    private final Map<String, Bucket> streamingBucketCache;
    private final ObjectMapper objectMapper;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response,
                         FilterChain chain) throws IOException, ServletException {

        HttpServletRequest  httpRequest  = (HttpServletRequest)  request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        if (!config.isEnabled()) {
            chain.doFilter(request, response);
            return;
        }

        String path = httpRequest.getRequestURI();

        // Only rate-limit API endpoints; pass actuator and swagger through freely
        if (!path.startsWith(API_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }

        boolean isStreamingPath = path.startsWith(STREAMING_PREFIX);
        String clientIp = resolveClientIp(httpRequest);
        String bucketKey = (isStreamingPath ? "streaming:" : "api:") + clientIp;

        Bucket bucket = isStreamingPath
                ? streamingBucketCache.computeIfAbsent(bucketKey, k -> config.newStreamingBucket())
                : apiBucketCache.computeIfAbsent(bucketKey, k -> config.newApiBucket());

        ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);

        if (probe.isConsumed()) {
            httpResponse.setHeader("X-Rate-Limit-Remaining",
                    String.valueOf(probe.getRemainingTokens()));
            chain.doFilter(request, response);
        } else {
            long retryAfterSeconds =
                    TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1;

            log.warn("Rate limit exceeded: ip={} path={} retryAfter={}s",
                    clientIp, path, retryAfterSeconds);

            httpResponse.setStatus(429);
            httpResponse.setContentType(MediaType.APPLICATION_JSON_VALUE);
            httpResponse.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            httpResponse.setHeader("X-Rate-Limit-Remaining", "0");

            ErrorResponse body = new ErrorResponse(
                    new ErrorResponse.ErrorDetail(
                            "RATE_LIMIT_EXCEEDED",
                            "Too many requests. Retry after " + retryAfterSeconds + " seconds.",
                            httpRequest.getHeader("X-Trace-Id"),
                            Map.of("retryAfterSeconds", retryAfterSeconds)
                    )
            );
            httpResponse.getWriter().write(objectMapper.writeValueAsString(body));
        }
    }

    /**
     * Resolves the real client IP, honouring {@code X-Forwarded-For} set by the
     * API Gateway or load balancer.
     */
    private String resolveClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            // X-Forwarded-For may contain a comma-separated chain; take the first
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
