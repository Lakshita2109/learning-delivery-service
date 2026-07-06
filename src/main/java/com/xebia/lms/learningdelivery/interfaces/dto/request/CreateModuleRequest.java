package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

@Schema(description = "Request to create a new module within a course")
public record CreateModuleRequest(

    @Schema(description = "ID of the course reference this module belongs to", required = true)
    @NotNull(message = "courseReferenceId is required")
    UUID courseReferenceId,

    @Schema(description = "Module title", example = "Introduction to Spring Boot", required = true)
    @NotBlank(message = "title must not be blank")
    @Size(max = 255, message = "title must not exceed 255 characters")
    String title,

    @Schema(description = "Optional module description")
    @Size(max = 4000, message = "description must not exceed 4000 characters")
    String description
) {}
