package com.nammakovai.osm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

/** Reading Overpass's JSON answer. No network: these are answers as the server sends them. */
class OverpassAnswerTests {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void pointsAndOutlinesBothGetAPin() {
        OsmSnapshot snapshot = OverpassClient.parse(json, """
                {"version": 0.6, "osm3s": {"timestamp_osm_base": "2026-12-19T18:43:06Z"},
                 "elements": [
                   {"type": "node", "id": 42, "lat": 11.0168, "lon": 76.9558,
                    "tags": {"amenity": "bank", "name": "Indian Bank"}},
                   {"type": "way", "id": 7, "center": {"lat": 11.02, "lon": 76.96},
                    "tags": {"amenity": "school", "name": "Corporation School"}},
                   {"type": "node", "id": 43, "lat": 11.0, "lon": 76.9}
                 ]}
                """);

        assertThat(snapshot.mapDate()).isEqualTo(Instant.parse("2026-12-19T18:43:06Z"));
        assertThat(snapshot.elements()).extracting(OsmElement::url).containsExactly(
                "https://www.openstreetmap.org/node/42", "https://www.openstreetmap.org/way/7");
        assertThat(snapshot.elements().get(1).latitude()).isEqualTo(11.02);
    }

    @Test
    void anAnswerThatStoppedHalfwayIsRefusedAsAWhole() {
        assertThatThrownBy(() -> OverpassClient.parse(json, """
                {"remark": "runtime error: Query timed out in \\"query\\" at line 3 after 181 seconds.",
                 "elements": [{"type": "node", "id": 1, "lat": 11, "lon": 77, "tags": {"name": "x"}}]}
                """)).isInstanceOf(OsmUnavailableException.class).hasMessageContaining("timed out");
    }

    @Test
    void anErrorPageIsNotAnAnswer() {
        assertThatThrownBy(() -> OverpassClient.parse(json, "<html><body>504 Gateway Timeout</body></html>"))
                .isInstanceOf(OsmUnavailableException.class);
        assertThatThrownBy(() -> OverpassClient.parse(json, "{\"version\": 0.6}"))
                .isInstanceOf(OsmUnavailableException.class);
    }
}
