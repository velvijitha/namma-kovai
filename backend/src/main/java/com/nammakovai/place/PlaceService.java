package com.nammakovai.place;

import com.nammakovai.category.Section;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.exception.InvalidFieldException;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.place.dto.CuisineResponse;
import com.nammakovai.place.dto.FilterOptions;
import com.nammakovai.place.dto.PlaceCard;
import com.nammakovai.place.dto.PlacePage;
import com.nammakovai.place.dto.PlaceQuery;
import com.nammakovai.place.dto.SpellingSuggestion;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What visitors see: only places with status ACTIVE. */
@Service
@Transactional(readOnly = true)
public class PlaceService {

    private final PlaceRepository places;
    private final PlaceSearch search;
    private final PlaceCards cards;
    private final CuisineRepository cuisines;

    public PlaceService(PlaceRepository places, PlaceSearch search, PlaceCards cards, CuisineRepository cuisines) {
        this.places = places;
        this.search = search;
        this.cards = cards;
        this.cuisines = cuisines;
    }

    /**
     * Every kind of place in one list, as on the section, area and search pages.
     *
     * @param type only this kind, or null for all
     */
    public PageResponse<PlaceCard> list(PlaceType type, PlaceQuery query, PageParams page) {
        checkPoint(query);
        PlaceSearch.Result result = search.find(type, query, page);
        return PageResponse.of(cards.inOrder(result.ids()), page, result.total());
    }

    /** Annotations check one field at a time. These rules are about two of them together. */
    private static void checkPoint(PlaceQuery query) {
        if ((query.lat() == null) != (query.lng() == null)) {
            throw new InvalidFieldException(query.lat() == null ? "lat" : "lng", "is needed too: a point has two numbers");
        }
        if (query.lat() == null && query.within() != null) {
            throw new InvalidFieldException("within", "needs lat and lng");
        }
        if (query.lat() == null && query.sort() == PlaceSort.NEAREST) {
            throw new InvalidFieldException("sort", "NEAREST needs lat and lng");
        }
    }

    /** "Did you mean ...?" Only when the corrected search really finds something. */
    public SpellingSuggestion correctSpelling(String text) {
        return new SpellingSuggestion(search.correct(text).filter(better -> search.count(better) > 0).orElse(null));
    }

    public FilterOptions filterOptions(Section section) {
        return new FilterOptions(places.findPriceLevels(section), places.countReviewed(section));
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
