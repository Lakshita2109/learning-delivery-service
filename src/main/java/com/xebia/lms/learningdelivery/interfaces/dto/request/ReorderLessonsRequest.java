package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to reorder lessons within a module")
public record ReorderLessonsRequest(

    @NotEmpty(message = "items must not be empty")
    @Valid
    List<LessonOrderItem> items
) {
    public record LessonOrderItem(
        @NotNull(message = "lessonId is required") UUID lessonId,
        @NotNull(message = "displayOrder is required")
        @Min(value = 0, message = "displayOrder must be >= 0") Integer displayOrder
    ) {}
}
