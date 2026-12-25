package com.nammakovai.osm;

import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import com.nammakovai.osm.OsmSyncRun.PlaceRef;
import com.nammakovai.osm.OsmSyncRun.Status;
import com.nammakovai.osm.OsmSyncRun.Trigger;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;

/**
 * The weekly OpenStreetMap check against a real database. The map's answers are made up
 * here, so the tests never depend on the real server.
 */
@IntegrationTest
class OsmSyncTests {

    @Autowired
    private OsmSyncService sync;

    @Autowired
    private TestAdmin admin;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void everyCategoryTheRulesCanChooseExists() {
        List<String> slugs = jdbc.queryForList("SELECT slug FROM categories", String.class);
        assertThat(slugs).containsAll(OsmCatalog.categorySlugs());
    }

    @Test
    void addsNewPlacesOnceAndReportsTheOnesThatHaveGoneFromTheMap() {
        long id = ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L);
        String biryaniName = newName("Test Biryani House");
        OsmElement biryani = node(id, 11.0168, 76.9558, Map.of("amenity", "restaurant", "name", biryaniName,
                "cuisine", "biryani;chinese", "addr:street", "Cross Cut Road", "website", "https://example.com/menu",
                "phone", "+91 98765 43210", "opening_hours", "Mo-Su 11:00-23:00"));
        // The same restaurant drawn a second time, as an outline 15 m away.
        OsmElement biryaniOutline = new OsmElement("way", id, 11.0169, 76.9559, biryani.tags());
        OsmElement school = node(id + 1, 11.03, 76.97, Map.of("amenity", "school", "name", newName("Test School")));
        OsmElement vegCafe = node(id + 2, 11.04, 76.98, Map.of("amenity", "cafe", "name", newName("Test Veg Cafe"),
                "diet:vegetarian", "only"));
        OsmElement viewpoint = node(id + 3, 11.05, 76.99, Map.of("tourism", "attraction", "name", "Nice View"));
        OsmElement atm = node(id + 4, 11.05, 76.99, Map.of("amenity", "atm", "name", "ATM"));

        OsmSyncRun first = sync.apply(snapshot(biryani, biryaniOutline, school, vegCafe, viewpoint, atm),
                Trigger.ADMIN, null, Instant.now());

        assertThat(first.status()).isEqualTo(Status.SUCCEEDED);
        assertThat(first.added()).isEqualTo(3);
        assertThat(first.duplicates()).as("the outline of the same restaurant").isEqualTo(1);
        assertThat(first.notSorted()).as("a vague attraction, and an ATM called only 'ATM'").isEqualTo(2);
        assertThat(first.addedPlaces()).extracting(PlaceRef::source)
                .containsExactlyInAnyOrder(biryani.url(), school.url(), vegCafe.url());

        Map<String, Object> place = jdbc.queryForMap("""
                SELECT p.id, p.status, p.verification_status, p.created_by, p.short_description, p.address,
                       p.website_url, p.phone, c.slug AS category
                FROM places p JOIN categories c ON c.id = p.category_id WHERE p.source = ?
                """, biryani.url());
        assertThat(place).containsEntry("status", "ACTIVE").containsEntry("verification_status", "NEEDS_VERIFICATION")
                .containsEntry("category", "restaurant").containsEntry("address", "Cross Cut Road, Coimbatore")
                .containsEntry("website_url", "https://example.com/menu");
        assertThat(place.get("created_by")).as("added by the system, not a person").isNull();
        assertThat(place.get("phone")).as("phone numbers from the map are never published").isNull();
        assertThat((String) place.get("short_description")).startsWith("Restaurant").contains("Serves");
        long placeId = ((Number) place.get("id")).longValue();
        assertThat(jdbc.queryForList("""
                SELECT c.slug FROM restaurant_cuisines rc JOIN cuisines c ON c.id = rc.cuisine_id
                WHERE rc.restaurant_id = ?
                """, String.class, placeId)).containsExactlyInAnyOrder("biryani", "chinese");
        assertThat(jdbc.queryForList("""
                SELECT action FROM audit_logs WHERE entity_type = 'PLACE' AND entity_id = ? AND actor_user_id IS NULL
                """, String.class, placeId)).containsExactlyInAnyOrder("CREATE", "PUBLISH");
        assertThat(jdbc.queryForObject("SELECT r.veg_type FROM restaurants r JOIN places p ON p.id = r.place_id"
                + " WHERE p.source = ?", String.class, vegCafe.url())).isEqualTo("PURE_VEG");

        // A week later the school has gone from the map. Nothing is added twice.
        OsmSyncRun second = sync.apply(snapshot(biryani, biryaniOutline, vegCafe, viewpoint, atm),
                Trigger.SCHEDULE, null, Instant.now());

        assertThat(second.status()).isEqualTo(Status.SUCCEEDED);
        assertThat(second.added()).isZero();
        assertThat(second.alreadyListed()).isEqualTo(2);
        assertThat(second.missingPlaces()).extracting(PlaceRef::source).contains(school.url())
                .doesNotContain(biryani.url());
        assertThat(jdbc.queryForObject("SELECT status FROM places WHERE source = ?", String.class, school.url()))
                .as("only reported, never archived by the job").isEqualTo("ACTIVE");
        assertThat(sync.recentRuns().getFirst().id()).isEqualTo(second.id());
        assertThat(sync.recentRuns().getFirst().missingPlaces()).extracting(PlaceRef::source).contains(school.url());

        jdbc.update("UPDATE places SET status = 'ARCHIVED' WHERE source = ANY (?)",
                (Object) new String[] {biryani.url(), school.url(), vegCafe.url()});
    }

    @Test
    void aPlaceWeListAlreadyIsNotAddedAgainButBranchesOfAChainAre() {
        long id = ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L);
        String college = newName("Test College of Engineering");
        admin.publishedListing(college, "engineering-colleges", null); // no pin, like a research lead
        String chain = newName("Test Chain Biryani");
        assertThat(admin.post("/restaurants", """
                {"details": {"categoryId": %d, "name": "%s", "shortDescription": "Only used by the tests",
                             "area": "R.S. Puram", "source": "Research lead"},
                 "vegType": null, "cuisineIds": []}""".formatted(admin.categoryId("RESTAURANT", "restaurant"), chain)))
                .hasStatus(201);

        String museum = newName("Test Museum");
        admin.draftDestination(museum); // pinned at 11.0168, 76.9558

        OsmElement sameCollege = node(id, 11.08, 76.95, Map.of("amenity", "college", "name", college));
        // The museum's building, drawn about 800 m from our pin: still the same museum.
        OsmElement sameMuseum = node(id + 1, 11.0240, 76.9558, Map.of("tourism", "museum", "name", museum));
        // The same restaurant name at two spots far apart: two branches of a chain.
        OsmElement branch = node(id + 2, 11.07, 76.94, Map.of("amenity", "restaurant", "name", chain));
        OsmElement otherBranch = node(id + 3, 11.10, 76.99, Map.of("amenity", "restaurant", "name", chain));
        OsmElement koil = node(id + 4, 11.06, 76.93, Map.of("amenity", "place_of_worship", "religion", "hindu",
                "name", "Koil"));
        OsmSyncRun run = sync.apply(snapshot(sameCollege, sameMuseum, branch, otherBranch, koil), Trigger.ADMIN,
                null, Instant.now());

        try {
            assertThat(run.duplicates()).as("the college and the museum we already list").isEqualTo(2);
            assertThat(run.addedPlaces()).extracting(PlaceRef::source)
                    .containsExactlyInAnyOrder(branch.url(), otherBranch.url());
            assertThat(run.notSorted()).as("a temple called only 'Koil'").isEqualTo(1);
        } finally {
            jdbc.update("UPDATE places SET status = 'ARCHIVED' WHERE source = ANY (?)",
                    (Object) new String[] {branch.url(), otherBranch.url()});
        }
    }

    @Test
    void anAnswerMissingManyOfOurPlacesChangesNothing() {
        long id = ThreadLocalRandom.current().nextLong(1_000_000_000L, 9_000_000_000L);
        List<OsmElement> schools = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            schools.add(node(id + i, 10.95 + i * 0.005, 76.90, Map.of("amenity", "school",
                    "name", newName("Test Gone School"))));
        }
        assertThat(sync.apply(new OsmSnapshot(Instant.now(), schools), Trigger.ADMIN, null, Instant.now()).added())
                .isEqualTo(20);
        OsmElement newBank = node(id + 100, 11.0, 76.95, Map.of("amenity", "bank", "name", newName("Test Bank")));

        try {
            OsmSyncRun broken = sync.apply(snapshot(newBank), Trigger.SCHEDULE, null, Instant.now());

            assertThat(broken.status()).isEqualTo(Status.FAILED);
            assertThat(broken.message()).contains("incomplete");
            assertThat(broken.missingPlaces()).isEmpty();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM places WHERE source = ?", Integer.class,
                    newBank.url())).isZero();
        } finally {
            jdbc.update("UPDATE places SET status = 'ARCHIVED' WHERE source = ANY (?)",
                    (Object) schools.stream().map(OsmElement::url).toArray(String[]::new));
        }
    }

    @Test
    void anAdminCanStartACheckAndSeeWhyItFailed() throws InterruptedException {
        MvcTestResult start = admin.post("/osm-sync/runs", null);
        assertThat(start).hasStatus(202);

        // The test settings point at a closed port, so this run fails within seconds.
        Instant deadline = Instant.now().plus(Duration.ofSeconds(30));
        OsmSyncRun latest = null;
        while (Instant.now().isBefore(deadline)) {
            latest = sync.recentRuns().stream().filter(run -> run.trigger() == Trigger.ADMIN
                    && run.status() == Status.FAILED && run.requestedBy() != null).findFirst().orElse(null);
            if (latest != null) {
                break;
            }
            Thread.sleep(200);
        }
        assertThat(latest).as("a failed run appears").isNotNull();
        assertThat(latest.message()).contains("could not be reached");
        assertThat(latest.added()).isZero();

        assertThat(admin.get("/osm-sync/runs")).hasStatusOk().bodyJson()
                .extractingPath("$[0].status").isNotNull();
    }

    private static OsmElement node(long id, double latitude, double longitude, Map<String, String> tags) {
        return new OsmElement("node", id, latitude, longitude, tags);
    }

    private static OsmSnapshot snapshot(OsmElement... elements) {
        return new OsmSnapshot(Instant.parse("2026-12-20T00:00:00Z"), List.of(elements));
    }
}
