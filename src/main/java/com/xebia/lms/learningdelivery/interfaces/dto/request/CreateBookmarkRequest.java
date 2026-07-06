package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

@Schema(description = "Request to create a navigation bookmark in a lesson")
public record CreateBookmarkRequest(

    @Schema(description = "Lesson position (seconds) for this bookmark", required = true)
    @NotNull(message = "timestampSeconds is required")
    @DecimalMin(value = "0.0", message = "timestampSeconds must be >= 0")
    BigDecimal timestampSeconds,

    @Schema(description = "Optional display label", example = "Key concept: dependency injection")
    @Size(max = 255, message = "label must not exceed 255 characters")
    String label
) {}
