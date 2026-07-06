package com.xebia.lms.learningdelivery.interfaces.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Cached course reference metadata (read-only)")
public record CourseReferenceResponse(
    @Schema(description = "Internal course reference UUID (this service's PK)") UUID id,
    @Schema(description = "External course UUID from the Course Service") UUID externalCourseId,
    @Schema(description = "Cached course title") String titleCache,
    @Schema(description = "Cached URL slug") String slugCache,
    @Schema(description = "Whether the course is currently published in Course Service") boolean publishedCache,
    @Schema(description = "Last sync timestamp") Instant lastSyncedAt,
    @Schema(description = "Module count") long moduleCount
) {}
