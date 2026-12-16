package com.nammakovai.review;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    @EntityGraph(attributePaths = "author")
    Page<Review> findByPlace_IdAndStatus(Long placeId, ReviewStatus status, Pageable page);

    @EntityGraph(attributePaths = "place")
    @Query("""
            select r from Review r
            where r.author.id = :userId and (:placeId is null or r.place.id = :placeId)""")
    Page<Review> findOwn(Long userId, Long placeId, Pageable page);

    @EntityGraph(attributePaths = {"author", "place"})
    @Query("select r from Review r where (:status is null or r.status = :status)")
    Page<Review> findForAdmin(ReviewStatus status, Pageable page);

    /**
     * Loads a review and locks its row until the transaction ends. A double click on "Save"
     * would otherwise count the change from 3 to 5 stars twice.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Review r where r.id = :id")
    Optional<Review> findByIdForUpdate(Long id);
}
