package com.nammakovai.place;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DestinationRepository extends JpaRepository<Destination, Long> {

    /** Every filter is optional. The pattern comes from PlaceService.likePattern. */
    @EntityGraph(attributePaths = {"category", "locality"})
    @Query("""
            select p from Destination p
            where p.status = com.nammakovai.place.PlaceStatus.ACTIVE
              and (:categorySlug is null or p.category.slug = :categorySlug)
              and (:hiddenGem is null or p.hiddenGem = :hiddenGem)
              and (:pattern is null or lower(p.name) like :pattern escape '!' or lower(p.area) like :pattern escape '!')""")
    Page<Destination> findPublic(String categorySlug, Boolean hiddenGem, String pattern, Pageable page);
}
