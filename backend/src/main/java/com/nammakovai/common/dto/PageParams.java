package com.nammakovai.common.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

/**
 * The ?page= and ?size= parameters of every list. The limits stop anyone from asking
 * for a million rows at once.
 */
public record PageParams(
        @Min(0) @Max(10_000) Integer page,
        @Min(1) @Max(50) Integer size) {

    public PageParams {
        page = page == null ? 0 : page;
        size = size == null ? 12 : size;
    }

    public PageRequest sortedBy(Sort sort) {
        return PageRequest.of(page, size, sort);
    }
}
