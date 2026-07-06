package com.xebia.lms.learningdelivery.interfaces.dto.common;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Generic paginated response wrapper, matching the platform pagination contract
 * (SDD LLD §3.6): {@code { items, page, size, total }}.
 */
@Schema(description = "Paginated response wrapper")
public record PageResponse<T>(
        @Schema(description = "Page items") List<T> items,
        @Schema(description = "Current zero-based page number") int page,
        @Schema(description = "Requested page size") int size,
        @Schema(description = "Total number of matching items") long total,
        @Schema(description = "Total number of pages") int totalPages
) {
    /**
     * Builds a {@link PageResponse} from a Spring Data {@link Page}, mapping each
     * element using the provided function.
     */
    public static <E, T> PageResponse<T> from(Page<E> page, Function<E, T> mapper) {
        return new PageResponse<>(
                page.getContent().stream().map(mapper).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
