package com.nammakovai.category.dto;

import com.nammakovai.category.Category;
import com.nammakovai.category.CategoryKind;
import com.nammakovai.category.Section;

/** DTO layer: the exact JSON sent to the frontend. The entity itself never leaves the backend. */
public record CategoryResponse(Long id, CategoryKind kind, Section section, String name, String slug,
        String description) {

    public static CategoryResponse from(Category category) {
        return new CategoryResponse(category.getId(), category.getKind(), category.getSection(), category.getName(),
                category.getSlug(), category.getDescription());
    }
}
