package com.nammakovai.area.dto;

import com.nammakovai.area.Area;

/** The short version, shown inside a place: enough for a link to the area page. */
public record AreaRef(String slug, String name) {

    public static AreaRef from(Area area) {
        return area == null ? null : new AreaRef(area.getSlug(), area.getName());
    }
}
