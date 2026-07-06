package com.xebia.lms.learningdelivery.interfaces.rest.v1.content;

import com.xebia.lms.learningdelivery.application.content.ManageModuleUseCase;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import com.xebia.lms.learningdelivery.interfaces.dto.common.PageResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.request.CreateModuleRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.ReorderModulesRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.request.UpdateModuleRequest;
import com.xebia.lms.learningdelivery.interfaces.dto.response.ModuleResponse;
import com.xebia.lms.learningdelivery.security.JwtClaimsExtractor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * REST controller for module management.
 * All endpoints require ADMIN or TRAINER role.
 */
@RestController
@RequestMapping(AppConstants.API_V1 + "/modules")
@RequiredArgsConstructor
@Tag(name = "Modules", description = "Learning module management within a course")
public class ModuleController {

    private final ManageModuleUseCase manageModuleUseCase;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    @Operation(summary = "Create a module within a course")
    @PostMapping
    public ResponseEntity<ModuleResponse> create(
            @Valid @RequestBody CreateModuleRequest request) {
        ModuleResponse response = manageModuleUseCase.create(
                request, jwtClaimsExtractor.currentPrincipal());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Get a module by ID")
    @GetMapping("/{moduleId}")
    public ResponseEntity<ModuleResponse> getById(@PathVariable UUID moduleId) {
        return ResponseEntity.ok(manageModuleUseCase.getById(moduleId));
    }

    @Operation(summary = "List all active modules for a course (paginated)")
    @GetMapping
    public ResponseEntity<PageResponse<ModuleResponse>> list(
            @RequestParam UUID courseReferenceId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int clampedSize = Math.min(size, AppConstants.MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(page, clampedSize,
                Sort.by("displayOrder").ascending());
        return ResponseEntity.ok(PageResponse.from(
                manageModuleUseCase.listByCourse(courseReferenceId, pageable),
                m -> m));
    }

    @Operation(summary = "Update module title and description")
    @PutMapping("/{moduleId}")
    public ResponseEntity<ModuleResponse> update(
            @PathVariable UUID moduleId,
            @Valid @RequestBody UpdateModuleRequest request) {
        return ResponseEntity.ok(manageModuleUseCase.update(
                moduleId, request, jwtClaimsExtractor.currentPrincipal()));
    }

    @Operation(summary = "Soft-delete a module")
    @DeleteMapping("/{moduleId}")
    public ResponseEntity<Void> delete(@PathVariable UUID moduleId) {
        manageModuleUseCase.delete(moduleId, jwtClaimsExtractor.currentPrincipal());
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Reorder modules within a course")
    @PutMapping("/reorder")
    public ResponseEntity<List<ModuleResponse>> reorder(
            @RequestParam UUID courseReferenceId,
            @Valid @RequestBody ReorderModulesRequest request) {
        return ResponseEntity.ok(manageModuleUseCase.reorder(
                courseReferenceId, request, jwtClaimsExtractor.currentPrincipal()));
    }
}
