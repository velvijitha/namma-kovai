package com.nammakovai.category;

import com.nammakovai.category.dto.CategoryCount;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.common.cache.PublicCache;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Arrays;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.type.TypeReference;

/** CONTROLLER layer: maps a URL to a service call. No business logic here. */
@RestController
@RequestMapping("/api/v1/categories")
@Tag(name = "Categories")
public class CategoryController {

    private static final TypeReference<List<CategoryCount>> CATEGORIES = new TypeReference<>() {
    };

    private final CategoryService categoryService;
    private final PublicCache cache;

    public CategoryController(CategoryService categoryService, PublicCache cache) {
        this.categoryService = categoryService;
        this.cache = cache;
    }

    @GetMapping
    @Operation(summary = "List categories with their number of listings, optionally of one kind or section")
    public List<CategoryCount> list(@RequestParam(required = false) CategoryKind kind,
            @RequestParam(required = false) Section section) {
        // The number of events in a category changes at midnight, so today's date belongs to the question.
        return cache.get("categories", Arrays.asList(CoimbatoreTime.today(), kind, section), CATEGORIES,
                () -> categoryService.list(kind, section));
    }
}
