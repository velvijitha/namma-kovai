package com.nammakovai.place;

import com.nammakovai.category.Section;
import com.nammakovai.common.cache.PublicCache;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.place.dto.CuisineResponse;
import com.nammakovai.place.dto.FilterOptions;
import com.nammakovai.place.dto.PlaceCard;
import com.nammakovai.place.dto.PlacePage;
import com.nammakovai.place.dto.PlaceQuery;
import com.nammakovai.place.dto.SpellingSuggestion;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.type.TypeReference;

/** The cache is asked here, before the service, so a remembered answer needs no database connection. */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Places")
public class PlaceController {

    private static final TypeReference<PageResponse<PlaceCard>> CARDS = new TypeReference<>() {
    };
    private static final TypeReference<PlacePage> PAGE = new TypeReference<>() {
    };
    private static final TypeReference<List<CuisineResponse>> CUISINES = new TypeReference<>() {
    };
    private static final TypeReference<FilterOptions> OPTIONS = new TypeReference<>() {
    };

    private final PlaceService placeService;
    private final PublicCache cache;

    public PlaceController(PlaceService placeService, PublicCache cache) {
        this.placeService = placeService;
        this.cache = cache;
    }

    @GetMapping("/places")
    @Operation(summary = "List places of every kind. All filters are optional, "
            + "e.g. section=STAYS&area=peelamedu or q=biryani peelamedu or sort=NEAREST&lat=11.0168&lng=76.9558")
    public PageResponse<PlaceCard> listPlaces(@Valid @ParameterObject PlaceQuery query,
            @Valid @ParameterObject PageParams page) {
        return list(null, query, page);
    }

    @GetMapping("/destinations")
    @Operation(summary = "List tourist destinations. All filters are optional, e.g. category=temples")
    public PageResponse<PlaceCard> listDestinations(
            @RequestParam(required = false) @Size(max = 80) String category,
            @RequestParam(required = false) Boolean hiddenGem,
            @RequestParam(required = false) @Size(max = 60) String q, @Valid @ParameterObject PageParams page) {
        return list(PlaceType.DESTINATION, PlaceQuery.simple(category, hiddenGem, q), page);
    }

    @GetMapping("/restaurants")
    @Operation(summary = "List places to eat. All filters are optional, e.g. category=cafe")
    public PageResponse<PlaceCard> listRestaurants(
            @RequestParam(required = false) @Size(max = 80) String category,
            @RequestParam(required = false) @Size(max = 60) String q, @Valid @ParameterObject PageParams page) {
        return list(PlaceType.RESTAURANT, PlaceQuery.simple(category, null, q), page);
    }

    private PageResponse<PlaceCard> list(PlaceType type, PlaceQuery query, PageParams page) {
        if (!query.askedByMany()) {
            return placeService.list(type, query, page);
        }
        return cache.get(type == null ? "places" : type.name(), List.of(query, page), CARDS,
                () -> placeService.list(type, query, page));
    }

    @GetMapping("/places/{slug}")
    @Operation(summary = "Show one place of any kind with all details")
    public PlacePage getPlace(@PathVariable String slug) {
        return cache.get("place", slug, PAGE, () -> placeService.getBySlug(slug));
    }

    @GetMapping("/places/did-you-mean")
    @Operation(summary = "Correct typing mistakes in a search, e.g. q=anapoorna gives annapoorna")
    public SpellingSuggestion didYouMean(@RequestParam @NotBlank @Size(max = 60) String q) {
        return placeService.correctSpelling(q);
    }

    @GetMapping("/places/filter-options")
    @Operation(summary = "Which price levels and how many reviewed places a section has")
    public FilterOptions filterOptions(@RequestParam(required = false) Section section) {
        return cache.get("filter-options", String.valueOf(section), OPTIONS, () -> placeService.filterOptions(section));
    }

    @GetMapping("/cuisines")
    @Operation(summary = "List all cuisines")
    public List<CuisineResponse> listCuisines() {
        return cache.get("cuisines", "all", CUISINES, placeService::listCuisines);
    }
}
