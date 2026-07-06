package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request to sync cached course reference metadata with the current state in Course Service.
 */
@Schema(description = "Sync a course reference cache with Course Service state")
public record SyncCourseReferenceRequest(

        @Schema(description = "Updated course title")
        @NotBlank(message = "titleCache must not be blank")
        @Size(max = 255)
        String titleCache,

        @Schema(description = "Updated URL slug")
        @NotBlank(message = "slugCache must not be blank")
        @Size(max = 255)
        String slugCache,

        @Schema(description = "Current published state in Course Service")
        boolean publishedCache
) {}
