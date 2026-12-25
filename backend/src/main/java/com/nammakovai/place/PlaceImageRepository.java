package com.nammakovai.place;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PlaceImageRepository extends JpaRepository<PlaceImage, Long> {

    long countByPlace_Id(Long placeId);

    List<PlaceImage> findByPlace_IdOrderBySortOrderAscIdAsc(Long placeId);

    Optional<PlaceImage> findFirstByPlace_IdOrderBySortOrderAscIdAsc(Long placeId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update PlaceImage i set i.cover = false where i.place.id = :placeId and i.cover = true")
    void removeCover(Long placeId);
}
