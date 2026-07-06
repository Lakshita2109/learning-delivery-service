package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

@Schema(description = "Request to create a learner note anchored to a lesson timestamp")
public record CreateNoteRequest(

    @Schema(description = "Lesson position (seconds) at which this note is anchored", required = true)
    @NotNull(message = "timestampSeconds is required")
    @DecimalMin(value = "0.0", message = "timestampSeconds must be >= 0")
    BigDecimal timestampSeconds,

    @Schema(description = "Note content", required = true)
    @NotBlank(message = "body must not be blank")
    @Size(max = 10000, message = "body must not exceed 10000 characters")
    String body
) {}
