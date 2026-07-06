package com.xebia.lms.learningdelivery.interfaces.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.IdempotencyKeyJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.IdempotencyKeyJpaRepository;
import com.xebia.lms.learningdelivery.util.HashUtil;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.util.ContentCachingRequestWrapper;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;

/**
 * Servlet filter implementing the {@code Idempotency-Key} header convention (SDD LLD §3.6).
 *
 * <p>For POST and PUT requests carrying an {@code Idempotency-Key} header:
 * <ol>
 *   <li>Compute a SHA-256 fingerprint of the request (method + path + body).</li>
 *   <li>If the key is new → proceed normally; persist the response on completion.</li>
 *   <li>If the key exists with the same fingerprint → replay the stored response.</li>
 *   <li>If the key exists with a different fingerprint → return 409 (client bug).</li>
 * </ol>
 *
 * <p>Only applies to {@code /api/v1} routes. Swagger / actuator traffic is excluded.
 */
@Slf4j
@Component
@Order(-90)
@RequiredArgsConstructor
public class IdempotencyKeyFilter implements Filter {

    private static final Set<String> UNSAFE_METHODS = Set.of("POST", "PUT");
    private static final Set<String> EXCLUDED_PREFIXES =
            Set.of("/actuator", "/api-docs", "/swagger-ui");

    private final IdempotencyKeyJpaRepository idempotencyKeyRepository;
    private final HashUtil hashUtil;
    private final ObjectMapper objectMapper;

    @Value("${app.idempotency.ttl-minutes:1440}")
    private long idempotencyTtlMinutes;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response,
                         FilterChain chain) throws IOException, ServletException {

        HttpServletRequest httpRequest = (HttpServletRequest) request;
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        String method = httpRequest.getMethod();
        String path = httpRequest.getRequestURI();
        String idempotencyKey = httpRequest.getHeader(AppConstants.HEADER_IDEMPOTENCY_KEY);

        // Skip non-unsafe methods, excluded paths, or requests without an idempotency key
        if (!UNSAFE_METHODS.contains(method) || isExcluded(path) || idempotencyKey == null) {
            chain.doFilter(request, response);
            return;
        }

        // Wrap request/response to capture body
        ContentCachingRequestWrapper cachedRequest = new ContentCachingRequestWrapper(httpRequest);
        ContentCachingResponseWrapper cachedResponse = new ContentCachingResponseWrapper(httpResponse);

        // Force body reading
        cachedRequest.getInputStream().readAllBytes();
        String body = new String(cachedRequest.getContentAsByteArray(), StandardCharsets.UTF_8);
        String requestHash = hashUtil.sha256Hex(method + path + body);

        Optional<IdempotencyKeyJpaEntity> existing =
                idempotencyKeyRepository.findByIdempotencyKey(idempotencyKey);

        if (existing.isPresent()) {
            IdempotencyKeyJpaEntity stored = existing.get();

            if (!stored.getRequestHash().equals(requestHash)) {
                // Same key, different payload → client bug
                log.warn("Idempotency key reused with different payload: key={}", idempotencyKey);
                httpResponse.setStatus(409);
                httpResponse.setContentType("application/json");
                httpResponse.getWriter().write("{\"error\":{\"code\":\"IDEMPOTENCY_KEY_CONFLICT\","
                        + "\"message\":\"Idempotency key was already used with a different request payload.\","
                        + "\"traceId\":\"" + httpRequest.getHeader(AppConstants.HEADER_TRACE_ID) + "\","
                        + "\"details\":{}}}");
                return;
            }

            // Same payload → replay stored response
            if (stored.getResponseStatus() != null && stored.getResponseBody() != null) {
                log.debug("Replaying idempotent response for key={}", idempotencyKey);
                httpResponse.setStatus(stored.getResponseStatus());
                httpResponse.setContentType("application/json");
                httpResponse.getWriter().write(stored.getResponseBody());
                return;
            }

            // Key exists but no stored response yet (concurrent request) → proceed
        } else {
            // Register the key before processing to claim it
            idempotencyKeyRepository.save(IdempotencyKeyJpaEntity.builder()
                    .idempotencyKey(idempotencyKey)
                    .requestHash(requestHash)
                    .createdAt(Instant.now())
                    .expiresAt(Instant.now().plusSeconds(idempotencyTtlMinutes * 60))
                    .build());
        }

        chain.doFilter(cachedRequest, cachedResponse);

        // Persist response
        int responseStatus = cachedResponse.getStatus();
        String responseBody = new String(cachedResponse.getContentAsByteArray(), StandardCharsets.UTF_8);

        idempotencyKeyRepository.findByIdempotencyKey(idempotencyKey).ifPresent(entity -> {
            entity.setResponseStatus(responseStatus);
            entity.setResponseBody(responseBody);
            idempotencyKeyRepository.save(entity);
        });

        cachedResponse.copyBodyToResponse();
    }

    private boolean isExcluded(String path) {
        return EXCLUDED_PREFIXES.stream().anyMatch(path::startsWith);
    }
}
