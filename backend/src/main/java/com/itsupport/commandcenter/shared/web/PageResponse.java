package com.itsupport.commandcenter.shared.web;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/**
 * Paginated response body used by every list endpoint (APPLICATION_ARCHITECTURE.md: {@code page},
 * {@code size} up to 200, {@code sort}). {@code page} is zero-based, as in the request.
 *
 * @param content       items of the current page
 * @param page          zero-based page number
 * @param size          requested page size
 * @param totalElements number of items across all pages
 * @param totalPages    number of pages
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public PageResponse {
        content = List.copyOf(Objects.requireNonNull(content, "content"));
    }

    /** Wraps a page whose items are already DTOs. */
    public static <T> PageResponse<T> from(Page<T> page) {
        return from(page, Function.identity());
    }

    /** Maps each item of the page (for example a projection) to its DTO. */
    public static <E, T> PageResponse<T> from(Page<E> page, Function<? super E, ? extends T> mapper) {
        Objects.requireNonNull(page, "page");
        Objects.requireNonNull(mapper, "mapper");
        List<T> items = page.getContent().stream().<T>map(mapper).toList();
        return new PageResponse<>(items, page.getNumber(), page.getSize(), page.getTotalElements(),
                page.getTotalPages());
    }
}
