package com.xebia.lms.learningdelivery.interfaces.dto.request;

import com.xebia.lms.learningdelivery.domain.content.LessonType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Request to create a new lesson within a module")
public record CreateLessonRequest(

    @Schema(description = "ID of the parent module", required = true)
    @NotNull(message = "moduleId is required")
    UUID moduleId,

    @Schema(description = "Lesson title", example = "Dependency Injection Basics", required = true)
    @NotBlank(message = "title must not be blank")
    @Size(max = 255, message = "title must not exceed 255 characters")
    String title,

    @Schema(description = "Lesson description or learning objectives")
    @Size(max = 4000, message = "description must not exceed 4000 characters")
    String description,

    @Schema(description = "Primary content type of this lesson", required = true)
    @NotNull(message = "lessonType is required")
    LessonType lessonType,

    @Schema(description = "Optional: UUID of a video asset managed by the Video Pipeline. "
            + "No FK constraint — this service stores the reference only.")
    UUID videoId,

    @Schema(description = "Optional: UTC timestamp for scheduled auto-publish. "
            + "Only relevant for APPROVED_SCHEDULED workflow status.")
    Instant scheduledPublishAt
) {}
