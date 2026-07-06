package com.xebia.lms.learningdelivery.interfaces.dto.response;

import com.xebia.lms.learningdelivery.domain.progress.ProgressStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "Aggregated learner progress for a course")
public record ProgressSummaryResponse(
    @Schema(description = "Learner UUID") UUID learnerId,
    @Schema(description = "Course reference UUID") UUID courseReferenceId,
    @Schema(description = "Overall course completion status") ProgressStatus courseStatus,
    @Schema(description = "Number of completed modules") long completedModules,
    @Schema(description = "Total modules in course") long totalModules,
    @Schema(description = "Timestamp when the course was completed; null if in progress") Instant courseCompletedAt,
    @Schema(description = "Per-lesson progress breakdown") List<WatchProgressResponse> lessonProgresses
) {}
