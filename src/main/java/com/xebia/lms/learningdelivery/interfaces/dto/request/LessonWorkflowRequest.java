package com.xebia.lms.learningdelivery.interfaces.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import java.time.Instant;

@Schema(description = "Request for a lesson workflow transition (submit / approve / reject / schedule)")
public record LessonWorkflowRequest(

    @Schema(description = "Reviewer comment (required on REJECTED, optional on APPROVED)")
    @Size(max = 2000, message = "reviewerComment must not exceed 2000 characters")
    String reviewerComment,

    @Schema(description = "If approving with a future publish date, specify it here (UTC). "
            + "Leave null to publish immediately on approval.")
    Instant scheduledPublishAt
) {}
