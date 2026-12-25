package com.nammakovai.place;

import com.nammakovai.category.Section;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Works for every kind of place at once. */
public interface PlaceRepository extends JpaRepository<Place, Long> {

    @EntityGraph(attributePaths = {"category", "locality"})
    Optional<Place> findBySlugAndStatus(String slug, PlaceStatus status);

    /** In any order: PlaceCards sorts them. */
    @EntityGraph(attributePaths = {"category", "locality"})
    List<Place> findByIdIn(Collection<Long> ids);

    boolean existsByIdAndStatus(Long id, PlaceStatus status);

    boolean existsBySlug(String slug);

    @Query("""
            select distinct r.priceLevel from Restaurant r
            where r.status = com.nammakovai.place.PlaceStatus.ACTIVE and r.priceLevel is not null
              and (:section is null or r.category.section = :section)
            order by r.priceLevel""")
    List<Integer> findPriceLevels(Section section);

    @Query("""
            select count(p) from Place p
            where p.status = com.nammakovai.place.PlaceStatus.ACTIVE and p.reviewCount > 0
              and (:section is null or p.category.section = :section)""")
    long countReviewed(Section section);

    /** Every filter is optional. The search also looks in the web address. */
    @EntityGraph(attributePaths = "category")
    @Query("""
            select p from Place p
            where (:status is null or p.status = :status)
              and (:verification is null or p.verificationStatus = :verification)
              and (:section is null or p.category.section = :section)
              and (:pattern is null
                   or lower(p.name) like :pattern escape '!'
                   or lower(p.area) like :pattern escape '!'
                   or p.slug like :pattern escape '!')""")
    Page<Place> findForAdmin(PlaceStatus status, VerificationStatus verification, Section section, String pattern,
            Pageable page);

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
