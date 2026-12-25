package com.nammakovai.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The administrator in our test stories. Adds places through the API, like the real one will. */
@TestComponent
public class TestAdmin {

    private static final String ADMIN = "/api/v1/admin";
    /** Well before the token's 15 minutes are over: on a slow computer all tests together take longer. */
    private static final Duration RENEW_AFTER = Duration.ofMinutes(5);

    private final TestBrowser browser;
    private final JdbcTemplate jdbc;
    private String token;
    private Instant loggedInAt;

    public TestAdmin(TestBrowser browser, JdbcTemplate jdbc) {
        this.browser = browser;
        this.jdbc = jdbc;
    }

    public record CreatedPlace(int id, String slug, int version) {
    }

    /** Keeps the token for a while, because checking a password is slow on purpose. */
    public synchronized String token() {
        if (token == null || loggedInAt.plus(RENEW_AFTER).isBefore(Instant.now())) {
            loggedInAt = Instant.now();
            token = browser.loginAs("admin@test.example", "test-admin-password").accessToken();
        }
        return token;
    }

    public MvcTestResult get(String path) {
        return browser.get(ADMIN + path, token());
    }

    public MvcTestResult post(String path, String json) {
        return browser.post(ADMIN + path, token(), json);
    }

    public MvcTestResult put(String path, String json) {
        return browser.put(ADMIN + path, token(), json);
    }

    public MvcTestResult delete(String path) {
        return browser.delete(ADMIN + path, token());
    }

    /** All tests share one database, so every place needs its own name. */
    public static String newName(String start) {
        return start + " " + UUID.randomUUID().toString().substring(0, 8);
    }

    public CreatedPlace draftDestination(String name) {
        return created(post("/destinations", destinationJson(name, "temples", null)));
    }

    public CreatedPlace publishedDestination() {
        CreatedPlace draft = draftDestination(newName("Destination"));
        assertThat(post("/places/" + draft.id() + "/publish", null)).hasStatusOk();
        return draft;
    }

    public CreatedPlace publishedRestaurant() {
        CreatedPlace draft = created(post("/restaurants", restaurantJson(newName("Restaurant"), "cafe", null)));
        assertThat(post("/places/" + draft.id() + "/publish", null)).hasStatusOk();
        return draft;
    }

    /** A published directory entry (hotel, hospital, college ...) without a map pin, like a research lead. */
    public CreatedPlace publishedListing(String name, String category, String area) {
        CreatedPlace draft = created(post("/listings", listingJson(name, category, area, null)));
        assertThat(post("/places/" + draft.id() + "/publish", null)).hasStatusOk();
        return draft;
    }

    public String listingJson(String name, String category, String area, Integer version) {
        return """
                {"details": {"categoryId": %d, "name": "%s", "shortDescription": "Only used by the tests",
                             "area": "Test area", "areaId": %s, "source": "Research lead"}, "version": %s}"""
                .formatted(categoryId("LISTING", category), name, area == null ? "null" : areaId(area), version);
    }

    public long areaId(String slug) {
        return jdbc.queryForObject("SELECT id FROM areas WHERE slug = ?", Long.class, slug);
    }

    public static CreatedPlace created(MvcTestResult result) {
        assertThat(result).hasStatus(201);
        String json = TestBrowser.body(result);
        return new CreatedPlace(JsonPath.read(json, "$.id"), JsonPath.read(json, "$.slug"),
                JsonPath.read(json, "$.version"));
    }

    public String destinationJson(String name, String category, Integer version) {
        return """
                {"details": %s, "hiddenGem": true, "entryFeeNote": "Free", "version": %s}"""
                .formatted(detailsJson(name, categoryId("DESTINATION", category)), version);
    }

    public String restaurantJson(String name, String category, Integer version) {
        return """
                {"details": %s, "priceLevel": 2, "vegType": "PURE_VEG", "cuisineIds": [%d, %d], "version": %s}"""
                .formatted(detailsJson(name, categoryId("RESTAURANT", category)),
                        cuisineId("kongu"), cuisineId("beverages"), version);
    }

    public static String detailsJson(String name, long categoryId) {
        return """
                {"categoryId": %d, "name": "%s", "shortDescription": "Only used by the tests",
                 "latitude": 11.0168, "longitude": 76.9558, "source": "Test data"}""".formatted(categoryId, name);
    }

    public long categoryId(String kind, String slug) {
        return jdbc.queryForObject("SELECT id FROM categories WHERE kind = ? AND slug = ?", Long.class, kind, slug);
    }

    private long cuisineId(String slug) {
        return jdbc.queryForObject("SELECT id FROM cuisines WHERE slug = ?", Long.class, slug);
    }

    public int auditRows(String entityType, int entityId) {
        return jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_type = ? AND entity_id = ?",
                Integer.class, entityType, entityId);
    }
}
