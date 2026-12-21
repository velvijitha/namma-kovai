package com.nammakovai.place;

import com.nammakovai.category.Section;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.common.validation.Texts;
import com.nammakovai.place.dto.CuisineResponse;
import com.nammakovai.place.dto.PlaceCard;
import com.nammakovai.place.dto.PlacePage;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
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

    /** The filters of GET /places. Every one may be null. */
    public record Filters(Section section, String category, String area, Scope scope, Boolean hiddenGem,
            VegType veg, String cuisine, String q) {
    }

    /** Every kind of place in one list, as on the section, area and search pages. */
    public PageResponse<PlaceCard> list(Filters filters, PageParams page) {
        // The order is written in the query itself (photos first), so the page has no sort.
        return PageResponse.of(places.findPublic(filters.section(), Texts.clean(filters.category()),
                Texts.clean(filters.area()), filters.scope(), filters.hiddenGem(), filters.veg(),
                Texts.clean(filters.cuisine()), likePattern(filters.q()), PageRequest.of(page.page(), page.size())),
                PlaceCard::from);
    }

    public PageResponse<PlaceCard> listDestinations(String categorySlug, Boolean hiddenGem, String search,
            PageParams page) {
        return PageResponse.of(destinations.findPublic(categorySlug, hiddenGem, likePattern(search),
                page.sortedBy(BY_NAME)), PlaceCard::from);
    }

    public PageResponse<PlaceCard> listRestaurants(String categorySlug, String search, PageParams page) {
        return PageResponse.of(restaurants.findPublic(categorySlug, likePattern(search), page.sortedBy(BY_NAME)),
                PlaceCard::from);
    }

    /**
     * A simple "contains" search until the real search arrives in Phase 7. % and _ are
     * wildcards in SQL LIKE, so they are escaped: searching for "100%" finds "100%", not everything.
     */
    static String likePattern(String search) {
        String text = Texts.clean(search);
        if (text == null) {
            return null;
        }
        String escaped = text.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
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
