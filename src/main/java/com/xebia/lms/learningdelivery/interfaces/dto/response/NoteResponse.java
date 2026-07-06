package com.xebia.lms.learningdelivery.interfaces.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Learner note response")
public record NoteResponse(
    @Schema(description = "Note UUID") UUID id,
    @Schema(description = "Lesson UUID") UUID lessonId,
    @Schema(description = "Timestamp anchor within the lesson (seconds)") BigDecimal timestampSeconds,
    @Schema(description = "Note content") String body,
    @Schema(description = "Creation timestamp (UTC)") Instant createdAt,
    @Schema(description = "Last update timestamp (UTC)") Instant updatedAt
) {}
