package com.nammakovai.osm;

import java.time.Instant;
import java.util.List;

/**
 * Everything one Overpass answer contained.
 *
 * @param mapDate when OpenStreetMap's data was last updated on the Overpass server
 */
public record OsmSnapshot(Instant mapDate, List<OsmElement> elements) {

    public OsmSnapshot {
        elements = List.copyOf(elements);
    }
}
