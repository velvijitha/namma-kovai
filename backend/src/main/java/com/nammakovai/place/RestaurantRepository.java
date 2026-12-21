package com.nammakovai.place;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {

    /** Every filter is optional. The pattern comes from PlaceService.likePattern. */
    @EntityGraph(attributePaths = {"category", "locality"})
    @Query("""
            select p from Restaurant p
            where p.status = com.nammakovai.place.PlaceStatus.ACTIVE
              and (:categorySlug is null or p.category.slug = :categorySlug)
              and (:pattern is null or lower(p.name) like :pattern escape '!' or lower(p.area) like :pattern escape '!')""")
    Page<Restaurant> findPublic(String categorySlug, String pattern, Pageable page);
}
