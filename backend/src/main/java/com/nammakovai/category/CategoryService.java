package com.nammakovai.category;

import com.nammakovai.category.dto.CategoryResponse;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** SERVICE layer: business rules and transactions. Knows nothing about HTTP. */
@Service
public class CategoryService {

    private final CategoryRepository categories;

    public CategoryService(CategoryRepository categories) {
        this.categories = categories;
    }

    /** @param kind only categories of this kind, or null for all of them */
    @Transactional(readOnly = true)
    public List<CategoryResponse> list(CategoryKind kind) {
        List<Category> found = kind == null
                ? categories.findAllByOrderByKindAscSortOrderAsc()
                : categories.findByKindOrderBySortOrderAsc(kind);
        return found.stream().map(CategoryResponse::from).toList();
    }
}
