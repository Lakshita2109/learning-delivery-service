package com.xebia.lms.learningdelivery.interfaces.dto.response;

import com.xebia.lms.learningdelivery.domain.content.LessonType;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Lesson details response")
public record LessonResponse(
    @Schema(description = "Lesson UUID") UUID id,
    @Schema(description = "Parent module UUID") UUID moduleId,
    @Schema(description = "Lesson title") String title,
    @Schema(description = "Lesson description") String description,
    @Schema(description = "Primary content type") LessonType lessonType,
    @Schema(description = "Zero-based display order within the module") int displayOrder,
    @Schema(description = "Current workflow status") LessonWorkflowStatus workflowStatus,
    @Schema(description = "Scheduled auto-publish timestamp (UTC); null if not scheduled") Instant scheduledPublishAt,
    @Schema(description = "Timestamp when lesson was first published (UTC); null if not yet published") Instant publishedAt,
    @Schema(description = "Reviewer comment from the most recent review (trainers/admins only)") String reviewerComment,
    @Schema(description = "Video asset UUID from the Video Pipeline; null if no video") UUID videoId,
    @Schema(description = "Number of attachments") long attachmentCount,
    @Schema(description = "Creation timestamp (UTC)") Instant createdAt,
    @Schema(description = "Last update timestamp (UTC)") Instant updatedAt
) {}
