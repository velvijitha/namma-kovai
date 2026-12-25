package com.nammakovai.osm;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Asks the Overpass API (a free, read-only search service for OpenStreetMap) for every named
 * place in and around Coimbatore. One question returns everything, so the server is asked
 * once per run, as its fair-use rule wants.
 */
@Component
public class OverpassClient {

    /** South, west, north, east: the city and its suburbs. Same box as the first import. */
    static final String BOX = "10.88,76.84,11.16,77.10";

    /**
     * Named places of the kinds we list. Kept the same as the query of the first import:
     * then a place we imported earlier and that is missing from the answer really is gone
     * from the map (or lost its name or type), and the run can report it.
     */
    static final String QUERY = """
            [out:json][timeout:180];
            (
              nwr["amenity"~"^(restaurant|cafe|fast_food|food_court|ice_cream|bar|pub|hospital|clinic|doctors|dentist|pharmacy|blood_bank|veterinary|bank|atm|police|fire_station|post_office|townhall|courthouse|library|cinema|theatre|bus_station|college|university|school|marketplace|events_venue|community_centre|fuel|charging_station|place_of_worship)$"]["name"](BOX);
              nwr["shop"~"^(mall|supermarket|department_store|clothes|jewelry|bakery|confectionery|books|electronics|mobile_phone|sports|furniture|hardware|optician|pet|bicycle|car_repair|motorcycle_repair)$"]["name"](BOX);
              nwr["tourism"~"^(hotel|guest_house|hostel|apartment|motel|museum|attraction|gallery|zoo|theme_park|viewpoint)$"]["name"](BOX);
              nwr["leisure"~"^(park|stadium|sports_centre|fitness_centre|swimming_pool|garden|pitch)$"]["name"](BOX);
              nwr["railway"~"^(station|halt)$"]["name"](BOX);
              nwr["aeroway"="aerodrome"]["name"](BOX);
              nwr["natural"="water"]["name"](BOX);
              nwr["office"~"^(government|courier)$"]["name"](BOX);
            );
            out center tags;
            """.replace("BOX", BOX);

    /** A plain name for our program. No personal details: the server does not need them. */
    private static final String USER_AGENT = "namma-kovai-backend/1.0 (weekly map check)";

    private final RestClient http;
    private final JsonMapper json;
    private final OsmSyncProperties properties;

    OverpassClient(JsonMapper json, OsmSyncProperties properties) {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
        JdkClientHttpRequestFactory requests = new JdkClientHttpRequestFactory(client);
        requests.setReadTimeout(properties.timeout());
        this.http = RestClient.builder()
                .requestFactory(requests)
                .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
                .build();
        this.json = json;
        this.properties = properties;
    }

    /** @throws OsmUnavailableException when the server is busy, unreachable or answers with an error */
    public OsmSnapshot fetch() {
        String answer;
        try {
            answer = http.post()
                    .uri(properties.overpassUrl())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body("data=" + URLEncoder.encode(QUERY, StandardCharsets.UTF_8))
                    .retrieve()
                    .body(String.class);
        } catch (RestClientException e) {
            throw new OsmUnavailableException("OpenStreetMap could not be reached: " + e.getMessage(), e);
        }
        return parse(json, answer);
    }

    /**
     * Turns the JSON answer into elements. Overpass reports a timeout or an overload as a
     * "remark" next to a PARTIAL list, so an answer with a remark is refused as a whole:
     * otherwise every place left out would look closed.
     */
    static OsmSnapshot parse(JsonMapper json, String answer) {
        Answer parsed;
        try {
            parsed = json.readValue(answer == null ? "" : answer, Answer.class);
        } catch (JacksonException e) {
            throw new OsmUnavailableException("OpenStreetMap's answer was not the expected JSON", e);
        }
        if (parsed.remark() != null && !parsed.remark().isBlank()) {
            throw new OsmUnavailableException("OpenStreetMap did not finish: " + parsed.remark());
        }
        if (parsed.elements() == null) {
            throw new OsmUnavailableException("OpenStreetMap's answer had no list of places");
        }

        List<OsmElement> elements = new ArrayList<>();
        for (RawElement raw : parsed.elements()) {
            Double latitude = raw.lat() != null ? raw.lat() : raw.center() == null ? null : raw.center().lat();
            Double longitude = raw.lon() != null ? raw.lon() : raw.center() == null ? null : raw.center().lon();
            if (raw.type() == null || latitude == null || longitude == null || raw.tags() == null) {
                continue; // nothing we could place on our map
            }
            elements.add(new OsmElement(raw.type(), raw.id(), latitude, longitude, new HashMap<>(raw.tags())));
        }
        return new OsmSnapshot(mapDate(parsed.osm3s()), elements);
    }

    private static Instant mapDate(Osm3s osm3s) {
        if (osm3s == null || osm3s.timestampOsmBase() == null) {
            return null;
        }
        try {
            return Instant.parse(osm3s.timestampOsmBase());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    // The parts of Overpass's JSON we read. Everything else in the answer is ignored.

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Answer(Osm3s osm3s, String remark, List<RawElement> elements) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Osm3s(@JsonProperty("timestamp_osm_base") String timestampOsmBase) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RawElement(String type, long id, Double lat, Double lon, Point center, Map<String, String> tags) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Point(Double lat, Double lon) {
    }
}
