package com.nammakovai.area.dto;

import com.nammakovai.area.Area;
import com.nammakovai.category.Section;
import java.util.Map;

/**
 * @param placeCount       public places on the area page
 * @param placesBySection  the same, split by section; only on the page of one area
 */
public record AreaResponse(Long id, String slug, String name, String description, long placeCount,
        Map<Section, Long> placesBySection) {

    public static AreaResponse from(Area area, long placeCount, Map<Section, Long> placesBySection) {
        return new AreaResponse(area.getId(), area.getSlug(), area.getName(), area.getDescription(), placeCount,
                placesBySection);
    }
}
