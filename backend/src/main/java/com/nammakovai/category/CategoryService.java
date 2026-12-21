package com.nammakovai.category;

import com.nammakovai.category.dto.CategoryCount;
import com.nammakovai.common.CoimbatoreTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** SERVICE layer: business rules and transactions. Knows nothing about HTTP. */
@Service
public class CategoryService {

    /** The order of the website's menu: Food first, then Stays, Visit, Shopping and so on. */
    private static final Comparator<Category> MENU_ORDER = Comparator
            .comparing((Category category) -> category.getSection().ordinal())
            .thenComparing(Category::getSortOrder)
            .thenComparing(Category::getId);

    private final CategoryRepository categories;

    public CategoryService(CategoryRepository categories) {
        this.categories = categories;
    }

    /**
     * @param kind    only categories of this kind, or null
     * @param section only categories of this part of the website, or null
     */
    @Transactional(readOnly = true)
    public List<CategoryCount> list(CategoryKind kind, Section section) {
        List<Category> found = section != null ? categories.findBySectionOrderBySortOrderAsc(section)
                : kind != null ? categories.findByKindOrderBySortOrderAsc(kind)
                : categories.findAll().stream().sorted(MENU_ORDER).toList();
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : categories.countAll(CoimbatoreTime.today())) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return found.stream()
                .filter(category -> kind == null || category.getKind() == kind)
                .map(category -> CategoryCount.from(category, counts.getOrDefault(category.getId(), 0L)))
                .toList();
    }
}
