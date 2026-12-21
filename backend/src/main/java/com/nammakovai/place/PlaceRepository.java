package com.nammakovai.place;

import com.nammakovai.category.Section;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

/** Works for every kind of place at once. */
public interface PlaceRepository extends JpaRepository<Place, Long> {

    /**
     * The filters of the public list. Every filter is optional (null = no filter). Subclass
     * fields are checked with "exists" subqueries, so the query stays one SELECT over places.
     */
    String PUBLIC_FILTERS = """
            from Place p left join p.locality a
            where p.status = com.nammakovai.place.PlaceStatus.ACTIVE
              and (:section is null or p.category.section = :section)
              and (:categorySlug is null or p.category.slug = :categorySlug)
              and (:areaSlug is null or a.slug = :areaSlug)
              and (:scope is null or p.scope = :scope)
              and (:hiddenGem is null
                   or exists (select d.id from Destination d where d.id = p.id and d.hiddenGem = :hiddenGem))
              and (:vegType is null
                   or exists (select r.id from Restaurant r where r.id = p.id and r.vegType = :vegType))
              and (:cuisineSlug is null
                   or exists (select r.id from Restaurant r join r.cuisines c where r.id = p.id and c.slug = :cuisineSlug))
              and (:pattern is null
                   or lower(p.name) like :pattern escape '!'
                   or lower(p.area) like :pattern escape '!'
                   or lower(p.shortDescription) like :pattern escape '!'
                   or lower(p.category.name) like :pattern escape '!'
                   or lower(a.name) like :pattern escape '!'
                   or exists (select r.id from Restaurant r join r.cuisines c
                              where r.id = p.id and lower(c.name) like :pattern escape '!'))
            """;

    /** Places with photos first (they make the better first impression), then by name. */
    @EntityGraph(attributePaths = {"category", "locality"})
    @Query(value = "select p " + PUBLIC_FILTERS + """
            order by case when exists (select i.id from PlaceImage i where i.place = p) then 0 else 1 end,
                     p.name, p.id""",
            countQuery = "select count(p) " + PUBLIC_FILTERS)
    Page<Place> findPublic(Section section, String categorySlug, String areaSlug, Scope scope, Boolean hiddenGem,
            VegType vegType, String cuisineSlug, String pattern, Pageable page);

    @EntityGraph(attributePaths = {"category", "locality"})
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
