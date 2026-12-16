package com.nammakovai.place;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface RestaurantRepository extends JpaRepository<Restaurant, Long> {

    @EntityGraph(attributePaths = "category")
    @Query("""
            select p from Restaurant p
            where p.status = com.nammakovai.place.PlaceStatus.ACTIVE
              and (:categorySlug is null or p.category.slug = :categorySlug)""")
    Page<Restaurant> findPublic(String categorySlug, Pageable page);
}
