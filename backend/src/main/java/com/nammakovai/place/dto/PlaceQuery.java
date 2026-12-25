package com.nammakovai.place.dto;

import com.nammakovai.category.Section;
import com.nammakovai.common.validation.Texts;
import com.nammakovai.place.PlaceSort;
import com.nammakovai.place.Scope;
import com.nammakovai.place.VegType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

/**
 * The filters and the order of GET /places. Every one may be left out.
 *
 * @param maxPrice  1 = budget ... 4 = expensive. Leaves out places whose price we do not know
 * @param minRating average of the reviews, 1 to 5. Leaves out places without a review
 * @param lat       together with lng: a point to measure distances from
 * @param within    only places at most this many kilometres from that point
 */
public record PlaceQuery(
        Section section,
        @Size(max = 80) String category,
        @Size(max = 80) String area,
        Scope scope,
        Boolean hiddenGem,
        VegType veg,
        @Size(max = 80) String cuisine,
        @Size(max = 60) String q,
        @Min(1) @Max(4) Integer maxPrice,
        @Min(1) @Max(5) Integer minRating,
        @DecimalMin("-90") @DecimalMax("90") Double lat,
        @DecimalMin("-180") @DecimalMax("180") Double lng,
        @DecimalMin("0.1") @DecimalMax("50") Double within,
        PlaceSort sort) {

    public PlaceQuery {
        category = Texts.clean(category);
        area = Texts.clean(area);
        cuisine = Texts.clean(cuisine);
        q = Texts.clean(q);
        sort = sort == null ? PlaceSort.SUGGESTED : sort;
    }

    /** The few filters of the two older addresses, /destinations and /restaurants. */
    public static PlaceQuery simple(String category, Boolean hiddenGem, String q) {
        return new PlaceQuery(null, category, null, null, hiddenGem, null, null, q, null, null, null, null, null,
                PlaceSort.NAME);
    }

    /**
     * Many people open the same section, so those lists are worth remembering. What somebody
     * types or where somebody stands is almost never asked twice.
     */
    public boolean askedByMany() {
        return q == null && lat == null;
    }
}
