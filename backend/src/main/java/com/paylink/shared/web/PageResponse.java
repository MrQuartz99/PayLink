package com.paylink.shared.web;

import java.util.List;
import org.springframework.data.domain.Page;

/** Standard paginated list envelope matching {@code {items, page, size, total}}. */
public record PageResponse<T>(List<T> items, int page, int size, long total) {

    public static <T> PageResponse<T> of(List<T> all) {
        return new PageResponse<>(List.copyOf(all), 0, all.size(), all.size());
    }

    public static <T> PageResponse<T> from(Page<T> springPage) {
        return new PageResponse<>(
                springPage.getContent(),
                springPage.getNumber(),
                springPage.getSize(),
                springPage.getTotalElements());
    }
}
