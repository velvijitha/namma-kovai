package com.nammakovai.category;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** REPOSITORY layer: Spring Data writes the SQL from these method names. */
public interface CategoryRepository extends JpaRepository<Category, Long> {

    List<Category> findByKindOrderBySortOrderAsc(CategoryKind kind);

    List<Category> findBySectionOrderBySortOrderAsc(Section section);

    /**
     * [category id, number] for every category: public places, or for event categories the
     * visible events that have not ended yet. Plain SQL, so this package needs no place or
     * event classes. One query for all categories instead of one per category.
     */
    @Query(nativeQuery = true, value = """
            SELECT c.id,
                   (SELECT count(*) FROM places p WHERE p.category_id = c.id AND p.status = 'ACTIVE')
                 + (SELECT count(*) FROM events e WHERE e.category_id = c.id
                       AND e.status IN ('PUBLISHED', 'POSTPONED', 'CANCELLED') AND e.end_date >= :today)
            FROM categories c""")
    List<Object[]> countAll(LocalDate today);
}
