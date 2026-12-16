package com.nammakovai.category;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** REPOSITORY layer: Spring Data writes the SQL from these method names. */
public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findAllByOrderByKindAscSortOrderAsc();

    List<Category> findByKindOrderBySortOrderAsc(CategoryKind kind);
}
