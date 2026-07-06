package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Request to update the body of an existing note")
public record UpdateNoteRequest(

    @Schema(description = "Updated note content", required = true)
    @NotBlank(message = "body must not be blank")
    @Size(max = 10000, message = "body must not exceed 10000 characters")
    String body
) {}
