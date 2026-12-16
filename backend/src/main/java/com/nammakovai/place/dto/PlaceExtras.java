package com.nammakovai.place.dto;

import com.nammakovai.place.Cuisine;
import com.nammakovai.place.Destination;
import com.nammakovai.place.Place;
import com.nammakovai.place.Restaurant;
import com.nammakovai.place.VegType;
import java.util.Comparator;
import java.util.List;

/** The fields that only one kind of place has. The other kind gets null for the whole block. */
public final class PlaceExtras {

    private PlaceExtras() {
    }

    public record DestinationInfo(boolean hiddenGem, String entryFeeNote) {

        static DestinationInfo from(Place place) {
            return place instanceof Destination destination
                    ? new DestinationInfo(destination.isHiddenGem(), destination.getEntryFeeNote())
                    : null;
        }
    }

    public record RestaurantInfo(Integer priceLevel, VegType vegType, List<CuisineResponse> cuisines) {

        static RestaurantInfo from(Place place) {
            return place instanceof Restaurant restaurant
                    ? new RestaurantInfo(restaurant.getPriceLevel(), restaurant.getVegType(),
                            restaurant.getCuisines().stream()
                                    .sorted(Comparator.comparing(Cuisine::getName))
                                    .map(CuisineResponse::from).toList())
                    : null;
        }
    }
}
