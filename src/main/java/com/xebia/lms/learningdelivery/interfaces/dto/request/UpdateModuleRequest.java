package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to update module metadata")
public record UpdateModuleRequest(

    @Schema(description = "Updated module title", required = true)
    @NotBlank(message = "title must not be blank")
    @Size(max = 255, message = "title must not exceed 255 characters")
    String title,

    @Schema(description = "Updated module description")
    @Size(max = 4000, message = "description must not exceed 4000 characters")
    String description
) {}
