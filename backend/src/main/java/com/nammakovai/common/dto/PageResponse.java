package com.nammakovai.common.dto;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** One page of a longer list, plus what the frontend needs to draw "Page 2 of 7". */
public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> toDto) {
        return new PageResponse<>(page.getContent().stream().map(toDto).toList(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    /** For lists that come from plain SQL: the finished items of this page and the number of all of them. */
    public static <T> PageResponse<T> of(List<T> items, PageParams page, long total) {
        return new PageResponse<>(items, page.page(), page.size(), total, (int) Math.ceilDiv(total, page.size()));
    }
}
