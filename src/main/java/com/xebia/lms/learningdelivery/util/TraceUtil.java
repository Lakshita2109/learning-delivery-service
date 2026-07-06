package com.xebia.lms.learningdelivery.util;

import com.xebia.lms.learningdelivery.constant.AppConstants;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.UUID;

/**
 * Utility for propagating and reading the gateway-injected trace identifier
 * (SDD LLD §3.6 — trace ID propagation).
 *
 * <p>The Gateway injects {@code X-Trace-Id} on every request. This service reads
 * it, stores it in the SLF4J {@link MDC} for structured logging, and echoes it in
 * the {@link com.xebia.lms.learningdelivery.interfaces.dto.common.ErrorResponse}
 * envelope so callers can correlate errors.
 */
@Component
public class TraceUtil {

    /** MDC key under which the trace ID is stored for log correlation. */
    public static final String MDC_TRACE_ID = "traceId";

    /**
     * Returns the trace ID from the current request's MDC context, falling back
     * to a new UUID if none is present (e.g. in scheduler/async contexts).
     */
    public String currentTraceId() {
        String fromMdc = MDC.get(MDC_TRACE_ID);
        if (fromMdc != null && !fromMdc.isBlank()) {
            return fromMdc;
        }
        // Try the current HTTP request if MDC was not set yet
        try {
            ServletRequestAttributes attrs =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attrs != null) {
                String fromHeader = attrs.getRequest().getHeader(AppConstants.HEADER_TRACE_ID);
                if (fromHeader != null && !fromHeader.isBlank()) {
                    return fromHeader;
                }
            }
        } catch (Exception ignored) {
            // Not in a web context (e.g. scheduler)
        }
        return UUID.randomUUID().toString();
    }

    /** Reads the trace ID from an HTTP request header. */
    public static String fromRequest(HttpServletRequest request) {
        String header = request.getHeader(AppConstants.HEADER_TRACE_ID);
        return (header != null && !header.isBlank()) ? header : UUID.randomUUID().toString();
    }

    /** Stores the trace ID in MDC for the current thread. */
    public static void setMdc(String traceId) {
        MDC.put(MDC_TRACE_ID, traceId);
    }

    /** Clears the trace ID from MDC (must be called at the end of each request). */
    public static void clearMdc() {
        MDC.remove(MDC_TRACE_ID);
    }
}
