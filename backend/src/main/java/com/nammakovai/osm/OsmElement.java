package com.nammakovai.osm;

import java.util.Map;

/**
 * One thing on OpenStreetMap: a point (node), an outline (way) or a group (relation).
 * For outlines and groups, latitude and longitude are the middle point Overpass works out.
 *
 * @param type "node", "way" or "relation"
 * @param tags OpenStreetMap's labels, e.g. amenity=restaurant, name=Annapoorna
 */
public record OsmElement(String type, long id, double latitude, double longitude, Map<String, String> tags) {

    public OsmElement {
        tags = Map.copyOf(tags);
    }

    /** The public page of this element. We store it as the place's source, so we can find it again. */
    public String url() {
        return "https://www.openstreetmap.org/" + type + "/" + id;
    }

    public String tag(String key) {
        return tags.get(key);
    }
}
