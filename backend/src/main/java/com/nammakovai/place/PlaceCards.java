package com.nammakovai.place;

import com.nammakovai.place.dto.PlaceCard;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * The second half of every list: a search in plain SQL finds the IDs in the right order, and this
 * loads the places themselves with one query for all of them.
 */
@Component
public class PlaceCards {

    private final PlaceRepository places;

    public PlaceCards(PlaceRepository places) {
        this.places = places;
    }

    /** Call it inside a transaction: photos and cuisines are loaded while the cards are made. */
    public List<PlaceCard> inOrder(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Place> found = places.findByIdIn(ids).stream()
                .collect(Collectors.toMap(Place::getId, Function.identity()));
        return ids.stream().filter(found::containsKey).map(found::get).map(PlaceCard::from).toList();
    }
}
