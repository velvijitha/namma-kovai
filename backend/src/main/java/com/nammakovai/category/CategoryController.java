package com.nammakovai.category;

import com.nammakovai.category.dto.CategoryCount;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** CONTROLLER layer: maps a URL to a service call. No business logic here. */
@RestController
@RequestMapping("/api/v1/categories")
@Tag(name = "Categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    @Operation(summary = "List categories with their number of listings, optionally of one kind or section")
    public List<CategoryCount> list(@RequestParam(required = false) CategoryKind kind,
            @RequestParam(required = false) Section section) {
        return categoryService.list(kind, section);
    }
}
