package com.xebia.lms.learningdelivery.interfaces.dto.request;

import com.xebia.lms.learningdelivery.domain.content.LessonType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

@Schema(description = "Request to update lesson metadata")
public record UpdateLessonRequest(

    @Schema(description = "Updated lesson title", required = true)
    @NotBlank(message = "title must not be blank")
    @Size(max = 255, message = "title must not exceed 255 characters")
    String title,

    @Schema(description = "Updated lesson description")
    @Size(max = 4000, message = "description must not exceed 4000 characters")
    String description,

    @Schema(description = "Updated primary content type", required = true)
    @NotNull(message = "lessonType is required")
    LessonType lessonType,

    @Schema(description = "Optional updated video asset UUID")
    UUID videoId,

    @Schema(description = "Optional updated scheduled publish timestamp")
    Instant scheduledPublishAt
) {}
