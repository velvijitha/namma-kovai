package com.nammakovai.place;

import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.place.dto.CuisineResponse;
import com.nammakovai.place.dto.PlaceCard;
import com.nammakovai.place.dto.PlacePage;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What visitors see: only places with status ACTIVE. */
@Service
@Transactional(readOnly = true)
public class PlaceService {

    // Two places may share a name. The ID keeps their order fixed, otherwise one could
    // appear on two pages and the other on none.
    private static final Sort BY_NAME = Sort.by("name", "id");

    private final PlaceRepository places;
    private final DestinationRepository destinations;
    private final RestaurantRepository restaurants;
    private final CuisineRepository cuisines;

    public PlaceService(PlaceRepository places, DestinationRepository destinations,
            RestaurantRepository restaurants, CuisineRepository cuisines) {
        this.places = places;
        this.destinations = destinations;
        this.restaurants = restaurants;
        this.cuisines = cuisines;
    }

    public PageResponse<PlaceCard> listDestinations(String categorySlug, PageParams page) {
        return PageResponse.of(destinations.findPublic(categorySlug, page.sortedBy(BY_NAME)), PlaceCard::from);
    }

    public PageResponse<PlaceCard> listRestaurants(String categorySlug, PageParams page) {
        return PageResponse.of(restaurants.findPublic(categorySlug, page.sortedBy(BY_NAME)), PlaceCard::from);
    }

    public PlacePage getBySlug(String slug) {
        return places.findBySlugAndStatus(slug, PlaceStatus.ACTIVE)
                .map(PlacePage::from)
                .orElseThrow(() -> new ResourceNotFoundException("This place does not exist."));
    }

    public List<CuisineResponse> listCuisines() {
        return cuisines.findAllByOrderByName().stream().map(CuisineResponse::from).toList();
    }
}
