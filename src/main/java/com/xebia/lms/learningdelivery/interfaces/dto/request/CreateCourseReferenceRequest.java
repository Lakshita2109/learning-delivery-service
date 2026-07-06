package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request to register a new course reference from the Course Service.
 *
 * <p>Called by the event consumer or admin sync endpoint when a course is published
 * in the Course Service. The data here is a read-only cache; the Course Service
 * remains the system of record.
 */
@Schema(description = "Register a cached course reference (admin/system use)")
public record CreateCourseReferenceRequest(

        @Schema(description = "Course Service primary key for this course", required = true)
        @NotNull(message = "externalCourseId is required")
        UUID externalCourseId,

        @Schema(description = "Course title (cached for display)", required = true)
        @NotBlank(message = "titleCache must not be blank")
        @Size(max = 255)
        String titleCache,

        @Schema(description = "URL slug (cached for routing)", required = true)
        @NotBlank(message = "slugCache must not be blank")
        @Size(max = 255)
        String slugCache,

        @Schema(description = "Whether the course is currently published in Course Service")
        boolean publishedCache
) {}
