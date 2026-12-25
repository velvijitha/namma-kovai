package com.nammakovai.myplaces;

import com.nammakovai.place.dto.PlaceCard;
import java.util.List;

/** @param because what this user likes about it, e.g. ["Biryani", "Peelamedu"], so the page can say why */
public record Recommendation(PlaceCard place, List<String> because) {
}
