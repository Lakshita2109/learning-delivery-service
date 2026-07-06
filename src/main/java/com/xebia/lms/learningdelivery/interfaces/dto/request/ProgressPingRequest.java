package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

@Schema(description = "Progress ping sent by the learner client at regular intervals")
public record ProgressPingRequest(

    @Schema(description = "Current position in the lesson (seconds from start)", required = true)
    @NotNull(message = "lastPositionSeconds is required")
    @DecimalMin(value = "0.0", message = "lastPositionSeconds must be >= 0")
    BigDecimal lastPositionSeconds,

    @Schema(description = "Total lesson duration in seconds (known from the player)")
    @DecimalMin(value = "0.0", message = "durationSeconds must be >= 0")
    BigDecimal durationSeconds,

    @Schema(description = "Percentage of the lesson consumed (0–100)", required = true)
    @NotNull(message = "percentageWatched is required")
    @DecimalMin(value = "0.0", message = "percentageWatched must be >= 0")
    @DecimalMax(value = "100.0", message = "percentageWatched must be <= 100")
    BigDecimal percentageWatched
) {}
