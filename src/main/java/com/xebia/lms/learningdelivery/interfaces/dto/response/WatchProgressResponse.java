package com.xebia.lms.learningdelivery.interfaces.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Learner progress state for a single lesson")
public record WatchProgressResponse(
    @Schema(description = "Lesson UUID") UUID lessonId,
    @Schema(description = "Last known position in seconds") BigDecimal lastPositionSeconds,
    @Schema(description = "Total lesson duration in seconds; null if not yet known") BigDecimal durationSeconds,
    @Schema(description = "Percentage of lesson consumed (0–100)") BigDecimal percentageWatched,
    @Schema(description = "True if lesson has been marked completed") boolean completed,
    @Schema(description = "Last progress update timestamp (UTC)") Instant updatedAt
) {}
