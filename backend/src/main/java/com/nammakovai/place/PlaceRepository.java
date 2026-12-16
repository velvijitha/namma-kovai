package com.nammakovai.place;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Works for both kinds of places at once. */
public interface PlaceRepository extends JpaRepository<Place, Long> {

    @EntityGraph(attributePaths = "category")
    Optional<Place> findBySlugAndStatus(String slug, PlaceStatus status);

    boolean existsByIdAndStatus(Long id, PlaceStatus status);

    boolean existsBySlug(String slug);

    @EntityGraph(attributePaths = "category")
    @Query("select p from Place p where (:status is null or p.status = :status)")
    Page<Place> findForAdmin(PlaceStatus status, Pageable page);

    /**
     * Lets the database do the adding. Reading the numbers, adding in Java and writing them
     * back would lose a review whenever two people post at the same moment.
     */
    @Modifying(flushAutomatically = true)
    @Query(nativeQuery = true, value = """
            UPDATE places SET rating_sum = rating_sum + :sumChange, review_count = review_count + :countChange
            WHERE id = :placeId""")
    void changeRating(Long placeId, int sumChange, int countChange);

    /** Makes other transactions that also lock this place wait until this one is finished. */
    @Query(nativeQuery = true, value = "SELECT id FROM places WHERE id = :placeId FOR NO KEY UPDATE")
    Optional<Long> lock(Long placeId);
}
