package com.xebia.lms.learningdelivery.interfaces.dto.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

/**
 * Platform-standard error envelope (SDD LLD §3.6).
 *
 * <pre>
 * {
 *   "error": {
 *     "code":    "RESOURCE_NOT_FOUND",
 *     "message": "Lesson not found: 3fa85f64...",
 *     "traceId": "abc123",
 *     "details": { ... }
 *   }
 * }
 * </pre>
 *
 * <p>All error responses from this service use this exact shape so that the
 * API Gateway and client SDKs can handle errors uniformly across all eleven
 * LMS services (SDD §Error Envelope Convention).
 */
@Schema(description = "Platform-standard error envelope")
public record ErrorResponse(
        @Schema(description = "Error detail object") ErrorDetail error) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "Error detail fields")
    public record ErrorDetail(
            @Schema(description = "Machine-readable error code", example = "RESOURCE_NOT_FOUND")
            String code,

            @Schema(description = "Human-readable error message", example = "Lesson not found")
            String message,

            @Schema(description = "Gateway-injected distributed trace identifier")
            String traceId,

            @Schema(description = "Optional structured additional context")
            @JsonInclude(JsonInclude.Include.NON_EMPTY)
            Map<String, Object> details
    ) {}
}
