package com.nammakovai.myplaces;

import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.place.dto.PlaceCard;
import com.nammakovai.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The two private lists of a user: saved places and recently viewed places. */
@RestController
@RequestMapping("/api/v1/users/me")
@Tag(name = "My places")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class MyPlacesController {

    private final MyPlacesService myPlaces;

    public MyPlacesController(MyPlacesService myPlaces) {
        this.myPlaces = myPlaces;
    }

    @GetMapping("/favourites")
    @Operation(summary = "List my saved places, last saved first")
    public PageResponse<PlaceCard> listFavourites(@CurrentUserId Long userId,
            @Valid @ParameterObject PageParams page) {
        return myPlaces.listFavourites(userId, page);
    }

    @GetMapping("/favourites/ids")
    @Operation(summary = "Only the IDs of my saved places, so a page can mark them in its lists")
    public List<Long> listFavouriteIds(@CurrentUserId Long userId) {
        return myPlaces.listFavouriteIds(userId);
    }

    /** PUT, because the result is the same however often it is sent: the place is saved. */
    @PutMapping("/favourites/{placeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Save a place. Saving it twice is fine")
    public void addFavourite(@CurrentUserId Long userId, @PathVariable Long placeId) {
        myPlaces.addFavourite(userId, placeId);
    }

    @DeleteMapping("/favourites/{placeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a place from my saved places")
    public void removeFavourite(@CurrentUserId Long userId, @PathVariable Long placeId) {
        myPlaces.removeFavourite(userId, placeId);
    }

    @GetMapping("/recently-viewed")
    @Operation(summary = "List the places I opened, last opened first")
    public PageResponse<PlaceCard> listRecentlyViewed(@CurrentUserId Long userId,
            @Valid @ParameterObject PageParams page) {
        return myPlaces.listRecentlyViewed(userId, page);
    }

    /** POST and not PUT, because each call counts one more view. */
    @PostMapping("/recently-viewed/{placeId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remember that I opened this place")
    public void recordView(@CurrentUserId Long userId, @PathVariable Long placeId) {
        myPlaces.recordView(userId, placeId);
    }

    @DeleteMapping("/recently-viewed")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Forget every place I opened")
    public void clearRecentlyViewed(@CurrentUserId Long userId) {
        myPlaces.clearRecentlyViewed(userId);
    }
}
