package com.xebia.lms.learningdelivery.interfaces.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Learner bookmark response")
public record BookmarkResponse(
    @Schema(description = "Bookmark UUID") UUID id,
    @Schema(description = "Lesson UUID") UUID lessonId,
    @Schema(description = "Timestamp anchor within the lesson (seconds)") BigDecimal timestampSeconds,
    @Schema(description = "Display label") String label,
    @Schema(description = "Creation timestamp (UTC)") Instant createdAt
) {}
