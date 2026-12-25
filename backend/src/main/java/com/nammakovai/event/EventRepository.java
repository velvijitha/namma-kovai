package com.nammakovai.event;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface EventRepository extends JpaRepository<Event, Long> {

    /** has_all_words is our own function in the database (V7): every word of the search is somewhere in the text. */
    String PUBLIC_FILTERS = """
            from Event e left join e.locality a
            where e.status in :statuses
              and (:categorySlug is null or e.category.slug = :categorySlug)
              and (:areaSlug is null or a.slug = :areaSlug)
              and (:search is null
                   or cast(has_all_words(concat(e.title, ' ', e.summary, ' ', coalesce(e.organizerName, ''), ' ',
                          coalesce(e.venueName, ''), ' ', e.category.name, ' ', coalesce(a.name, '')), cast(:search as String)) as Boolean) = true)
            """;

    /** Events that have not ended yet, soonest first. */
    @EntityGraph(attributePaths = {"category", "locality", "venuePlace"})
    @Query(value = "select e " + PUBLIC_FILTERS + " and e.endDate >= :today order by e.startDate, e.title, e.id",
            countQuery = "select count(e) " + PUBLIC_FILTERS + " and e.endDate >= :today")
    Page<Event> findUpcoming(Collection<EventStatus> statuses, String categorySlug, String areaSlug, String search,
            LocalDate today, Pageable page);

    /** Events that are over, most recent first. */
    @EntityGraph(attributePaths = {"category", "locality", "venuePlace"})
    @Query(value = "select e " + PUBLIC_FILTERS + " and e.endDate < :today order by e.startDate desc, e.title, e.id",
            countQuery = "select count(e) " + PUBLIC_FILTERS + " and e.endDate < :today")
    Page<Event> findPast(Collection<EventStatus> statuses, String categorySlug, String areaSlug, String search,
            LocalDate today, Pageable page);

    @EntityGraph(attributePaths = {"category", "locality", "venuePlace"})
    Optional<Event> findBySlugAndStatusIn(String slug, Collection<EventStatus> statuses);

    @EntityGraph(attributePaths = "category")
    @Query("select e from Event e where (:status is null or e.status = :status)")
    Page<Event> findForAdmin(EventStatus status, Pageable page);

    boolean existsBySlug(String slug);
}
