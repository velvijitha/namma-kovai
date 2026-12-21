package com.nammakovai.area;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AreaRepository extends JpaRepository<Area, Long> {

    List<Area> findAllByOrderBySortOrder();

    Optional<Area> findBySlug(String slug);

    /** [area id, number of public places]. Plain SQL, so this package needs no place classes. */
    @Query(nativeQuery = true, value = """
            SELECT area_id, count(*) FROM places
            WHERE status = 'ACTIVE' AND area_id IS NOT NULL
            GROUP BY area_id""")
    List<Object[]> countPlaces();

    /** [section, number of public places] in one area, for the area page. */
    @Query(nativeQuery = true, value = """
            SELECT c.section, count(*) FROM places p JOIN categories c ON c.id = p.category_id
            WHERE p.status = 'ACTIVE' AND p.area_id = :areaId
            GROUP BY c.section""")
    List<Object[]> countPlacesBySection(Long areaId);
}
