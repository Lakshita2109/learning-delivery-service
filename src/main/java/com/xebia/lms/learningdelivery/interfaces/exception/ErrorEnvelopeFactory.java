package com.xebia.lms.learningdelivery.interfaces.exception;

import com.xebia.lms.learningdelivery.interfaces.dto.common.ErrorResponse;
import com.xebia.lms.learningdelivery.util.TraceUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Factory for building the platform-standard error envelope.
 *
 * <p>Ensures that every error response from this service follows the shape
 * mandated by SDD LLD §3.6:
 * <pre>
 * { "error": { "code": "...", "message": "...", "traceId": "...", "details": { ... } } }
 * </pre>
 */
@Component
@RequiredArgsConstructor
public class ErrorEnvelopeFactory {

    private final TraceUtil traceUtil;

    public ErrorResponse build(String code, String message) {
        return build(code, message, null);
    }

    public ErrorResponse build(String code, String message, Map<String, Object> details) {
        return new ErrorResponse(new ErrorResponse.ErrorDetail(
                code, message, traceUtil.currentTraceId(), details));
    }
}
