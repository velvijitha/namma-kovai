package com.nammakovai.place;

import com.nammakovai.category.Section;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.place.dto.CuisineResponse;
import com.nammakovai.place.dto.PlaceCard;
import com.nammakovai.place.dto.PlacePage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Places")
public class PlaceController {

    private final PlaceService placeService;

    public PlaceController(PlaceService placeService) {
        this.placeService = placeService;
    }

    @GetMapping("/places")
    @Operation(summary = "List places of every kind. All filters are optional, e.g. section=STAYS&area=peelamedu")
    public PageResponse<PlaceCard> listPlaces(
            @RequestParam(required = false) Section section,
            @RequestParam(required = false) @Size(max = 80) String category,
            @RequestParam(required = false) @Size(max = 80) String area,
            @RequestParam(required = false) Scope scope,
            @RequestParam(required = false) Boolean hiddenGem,
            @RequestParam(required = false) VegType veg,
            @RequestParam(required = false) @Size(max = 80) String cuisine,
            @RequestParam(required = false) @Size(max = 60) String q,
            @Valid @ParameterObject PageParams page) {
        return placeService.list(new PlaceService.Filters(section, category, area, scope, hiddenGem, veg, cuisine, q),
                page);
    }

    @GetMapping("/destinations")
    @Operation(summary = "List tourist destinations. All filters are optional, e.g. category=temples")
    public PageResponse<PlaceCard> listDestinations(
            @RequestParam(required = false) String category, @RequestParam(required = false) Boolean hiddenGem,
            @RequestParam(required = false) @Size(max = 60) String q, @Valid @ParameterObject PageParams page) {
        return placeService.listDestinations(category, hiddenGem, q, page);
    }

    @GetMapping("/restaurants")
    @Operation(summary = "List places to eat. All filters are optional, e.g. category=cafe")
    public PageResponse<PlaceCard> listRestaurants(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) @Size(max = 60) String q, @Valid @ParameterObject PageParams page) {
        return placeService.listRestaurants(category, q, page);
    }

    @GetMapping("/places/{slug}")
    @Operation(summary = "Show one place of any kind with all details")
    public PlacePage getPlace(@PathVariable String slug) {
        return placeService.getBySlug(slug);
    }

    @GetMapping("/cuisines")
    @Operation(summary = "List all cuisines")
    public List<CuisineResponse> listCuisines() {
        return placeService.listCuisines();
    }
}
