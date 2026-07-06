package com.xebia.lms.learningdelivery.interfaces.rest.v1.admin;

import com.xebia.lms.learningdelivery.application.content.OutboxManagementUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.domain.shared.OutboxStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.OutboxJpaEntity;
import com.xebia.lms.learningdelivery.interfaces.dto.common.PageResponse;
import com.xebia.lms.learningdelivery.security.JwtClaimsExtractor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * Admin REST controller for transactional outbox management.
 *
 * <p>Exposes visibility into the DLQ (DEAD-letter entries) and allows
 * authorised admins to replay entries that exhausted all retry attempts.
 *
 * <p>Only {@code ADMIN} role may call these endpoints.
 */
@RestController
@RequestMapping(AppConstants.API_V1 + "/admin/outbox")
@RequiredArgsConstructor
@Tag(name = "Admin — Outbox",
     description = "Transactional outbox management and DLQ replay (ADMIN only)")
public class OutboxAdminController {

    private final OutboxManagementUseCase outboxManagementUseCase;
    private final JwtClaimsExtractor      jwtClaimsExtractor;

    @Operation(
            summary = "Get outbox status summary (ADMIN)",
            description = "Returns counts of outbox entries by status (PENDING, FAILED, DEAD, SENT). "
                    + "Useful for monitoring dashboards."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Status counts returned"),
            @ApiResponse(responseCode = "403", description = "Caller is not ADMIN")
    })
    @GetMapping("/summary")
    public ResponseEntity<Map<String, Long>> summary() {
        return ResponseEntity.ok(
                outboxManagementUseCase.statusSummary(
                        jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(
            summary = "List outbox entries by status (ADMIN)",
            description = "Paginated list of outbox entries. Use status=DEAD to see DLQ entries "
                    + "that have exhausted all retry attempts and require manual intervention."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page of outbox entries"),
            @ApiResponse(responseCode = "403", description = "Caller is not ADMIN")
    })
    @GetMapping
    public ResponseEntity<PageResponse<OutboxJpaEntity>> list(
            @RequestParam(defaultValue = "DEAD") OutboxStatus status,
            @RequestParam(defaultValue = "0")    int page,
            @RequestParam(defaultValue = "20")   int size) {

        return ResponseEntity.ok(PageResponse.from(
                outboxManagementUseCase.listByStatus(
                        status, page, size,
                        jwtClaimsExtractor.currentPrincipal()),
                e -> e));
    }

    @Operation(
            summary = "Replay a DEAD outbox entry (ADMIN)",
            description = "Resets a DEAD-letter outbox entry to PENDING so the relay worker "
                    + "picks it up on the next poll cycle. "
                    + "Only applicable to entries with status DEAD. "
                    + "The replay is audited with action DLQ_REPLAYED."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Entry reset to PENDING for replay"),
            @ApiResponse(responseCode = "403", description = "Caller is not ADMIN"),
            @ApiResponse(responseCode = "404", description = "Outbox entry not found"),
            @ApiResponse(responseCode = "409", description = "Entry is not in DEAD status")
    })
    @PostMapping("/{outboxId}/replay")
    public ResponseEntity<Void> replay(@PathVariable UUID outboxId) {
        outboxManagementUseCase.replay(outboxId,
                jwtClaimsExtractor.currentPrincipal());
        return ResponseEntity.noContent().build();
    }
}
