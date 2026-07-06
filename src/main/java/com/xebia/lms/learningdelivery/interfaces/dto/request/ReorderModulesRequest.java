package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;

@Schema(description = "Request to reorder modules within a course")
public record ReorderModulesRequest(

    @Schema(description = "Ordered list of module IDs with their new positions", required = true)
    @NotEmpty(message = "items must not be empty")
    @Valid
    List<ModuleOrderItem> items
) {
    @Schema(description = "A single module reorder entry")
    public record ModuleOrderItem(

        @Schema(description = "Module ID", required = true)
        @NotNull(message = "moduleId is required")
        UUID moduleId,

        @Schema(description = "New zero-based display order", minimum = "0", required = true)
        @NotNull(message = "displayOrder is required")
        @Min(value = 0, message = "displayOrder must be >= 0")
        Integer displayOrder
    ) {}
}
