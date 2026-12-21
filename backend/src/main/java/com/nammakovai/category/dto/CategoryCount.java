package com.nammakovai.category.dto;

import com.nammakovai.category.Category;
import com.nammakovai.category.CategoryKind;
import com.nammakovai.category.Section;

/**
 * A category in the category list, with how many public places (or upcoming events) it
 * has. The website shows empty categories as a map search instead of an empty page.
 */
public record CategoryCount(Long id, CategoryKind kind, Section section, String name, String slug,
        String description, long count) {

    public static CategoryCount from(Category category, long count) {
        return new CategoryCount(category.getId(), category.getKind(), category.getSection(), category.getName(),
                category.getSlug(), category.getDescription(), count);
    }
}
