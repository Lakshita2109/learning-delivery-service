package com.xebia.lms.learningdelivery.interfaces.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Module details response")
public record ModuleResponse(
    @Schema(description = "Module UUID") UUID id,
    @Schema(description = "Parent course reference UUID") UUID courseReferenceId,
    @Schema(description = "Module title") String title,
    @Schema(description = "Module description") String description,
    @Schema(description = "Zero-based display order within the course") int displayOrder,
    @Schema(description = "Lesson count within this module") long lessonCount,
    @Schema(description = "Creation timestamp (UTC)") Instant createdAt,
    @Schema(description = "Last update timestamp (UTC)") Instant updatedAt
) {}
