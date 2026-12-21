package com.nammakovai.place;

import static com.nammakovai.support.TestAdmin.created;
import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestAdmin.CreatedPlace;
import com.nammakovai.support.TestBrowser;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Directory listings (hotels, hospitals, colleges ...), places without a map pin, the
 * verification labels, and the filters of the one search that covers every section.
 */
@IntegrationTest
class ListingAndFilterTests {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestAdmin admin;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void aListingWithoutAMapPinIsShownAsNeedingVerification() {
        CreatedPlace hospital = admin.publishedListing(newName("Hospital"), "hospitals", "peelamedu");

        MvcTestResult page = mvc.get().uri("/api/v1/places/" + hospital.slug()).exchange();
        assertThat(page).hasStatusOk();
        assertThat(page).bodyJson().extractingPath("$.type").isEqualTo("LISTING");
        assertThat(page).bodyJson().extractingPath("$.category.section").isEqualTo("HEALTH");
        assertThat(page).bodyJson().extractingPath("$.latitude").isNull();
        assertThat(page).bodyJson().extractingPath("$.verification").isEqualTo("NEEDS_VERIFICATION");
        assertThat(page).bodyJson().extractingPath("$.locality.slug").isEqualTo("peelamedu");
        assertThat(page).bodyJson().extractingPath("$.scope").isEqualTo("CITY");
        assertThat(page).bodyJson().extractingPath("$.closure").isNull();
    }

    @Test
    void aListingNeedsADirectoryCategory() {
        String json = admin.listingJson(newName("Wrong"), "hospitals", null, null)
                .replace("\"categoryId\": " + admin.categoryId("LISTING", "hospitals"),
                        "\"categoryId\": " + admin.categoryId("RESTAURANT", "cafe"));

        expectProblemWith("details.categoryId", admin.post("/listings", json));
        expectProblemWith("details.areaId", admin.post("/listings",
                admin.listingJson(newName("Nowhere"), "hospitals", null, null).replace("\"areaId\": null",
                        "\"areaId\": 999999")));
    }

    @Test
    void verificationLabelsFollowTheRules() {
        String base = admin.listingJson(newName("Hotel"), "budget-stays", null, null);
        String today = CoimbatoreTime.today().toString();

        expectProblemWith("details.verifiedOn", admin.post("/listings",
                base.replace("\"source\"", "\"verifiedOn\": \"" + today + "\", \"verification\": \"NEEDS_VERIFICATION\", \"source\"")));
        expectProblemWith("details.verifiedOn", admin.post("/listings",
                base.replace("\"source\"", "\"verification\": \"PLATFORM_CONFIRMED\", \"source\"")));
        expectProblemWith("details.latitude", admin.post("/listings",
                base.replace("\"source\"", "\"verification\": \"VERIFIED\", \"verifiedOn\": \"" + today + "\", \"source\"")));
        expectProblemWith("details.longitude", admin.post("/listings",
                base.replace("\"source\"", "\"latitude\": 11.0, \"source\"")));

        // Seen on a booking platform today: allowed without a map pin.
        MvcTestResult seen = admin.post("/listings", base.replace("\"source\"",
                "\"verification\": \"PLATFORM_CONFIRMED\", \"verifiedOn\": \"" + today + "\", \"source\""));
        assertThat(seen).hasStatus(201).bodyJson().extractingPath("$.details.verification")
                .isEqualTo("PLATFORM_CONFIRMED");
    }

    @Test
    void anAdminCanEditAListingAndMarkItClosed() {
        CreatedPlace hotel = created(admin.post("/listings", admin.listingJson(newName("Hotel"), "resorts", null, null)));
        String edited = admin.listingJson("Renamed resort", "resorts", "kovaipudur", hotel.version())
                .replace("\"source\"", "\"scope\": \"DISTRICT\", \"closure\": \"TEMPORARILY_CLOSED\", \"source\"");

        MvcTestResult result = admin.put("/listings/" + hotel.id(), edited);
        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.details.scope").isEqualTo("DISTRICT");
        assertThat(result).bodyJson().extractingPath("$.details.closure").isEqualTo("TEMPORARILY_CLOSED");
        assertThat(result).bodyJson().extractingPath("$.slug").isEqualTo(hotel.slug());
        assertThat(admin.auditRows("PLACE", hotel.id())).isEqualTo(2);
        // Someone else's old copy is refused instead of silently overwriting this edit.
        assertThat(admin.put("/listings/" + hotel.id(), edited)).hasStatus(409);
    }

    @Test
    void oneSearchFiltersEverySection() {
        String hospital = admin.publishedListing(newName("Filter hospital"), "hospitals", "peelamedu").slug();
        String cafe = admin.publishedRestaurant().slug();
        String temple = admin.publishedDestination().slug();

        assertThat(slugs("section=HEALTH")).contains(hospital).doesNotContain(cafe, temple);
        assertThat(slugs("section=FOOD")).contains(cafe).doesNotContain(hospital, temple);
        assertThat(slugs("section=VISIT")).contains(temple).doesNotContain(hospital, cafe);
        assertThat(slugs("category=hospitals")).contains(hospital).doesNotContain(cafe);
        assertThat(slugs("area=peelamedu")).contains(hospital).doesNotContain(cafe, temple);
        assertThat(slugs("area=gandhipuram")).doesNotContain(hospital);
        assertThat(slugs("scope=DISTRICT")).doesNotContain(hospital, cafe, temple);
        assertThat(slugs("cuisine=kongu&veg=PURE_VEG")).contains(cafe).doesNotContain(hospital);
        assertThat(slugs("cuisine=chinese")).doesNotContain(cafe);
        assertThat(slugs("veg=VEG_AND_NON_VEG")).doesNotContain(cafe);
        assertThat(slugs("hiddenGem=true")).contains(temple).doesNotContain(cafe);

        String word = hospital.substring(hospital.length() - 8);
        assertThat(slugs("q=" + word)).containsExactly(hospital);
        assertThat(slugs("q=" + word + "&section=FOOD")).isEmpty();
        // The area name and the category name are searched too.
        assertThat(slugs("q=peelamedu")).contains(hospital);
        assertThat(slugs("q=hospitals&area=peelamedu")).contains(hospital);
    }

    @Test
    void refusesFilterValuesItDoesNotKnow() {
        for (String query : List.of("section=NIGHTLIFE", "scope=STATE", "veg=VEGAN", "q=" + "x".repeat(61))) {
            assertThat(mvc.get().uri("/api/v1/places?" + query)).as(query).hasStatus(400);
        }
        assertThat(slugs("area=no-such-area")).isEmpty();
    }

    /**
     * Cards of every kind in one list must not need extra queries for each card (the N+1 problem).
     * Both pages hold all three kinds: names sort as "1 destination", "1 listing", "1 restaurant", "2 ...".
     */
    @Test
    void mixedListsDoNotNeedMoreQueries() {
        String word = newName("Mixed").substring(6);
        for (int i = 1; i <= 3; i++) {
            publish(admin.post("/destinations", admin.destinationJson(word + " " + i + " destination", "temples", null)));
            publish(admin.post("/listings", admin.listingJson(word + " " + i + " listing", "schools", "ganapathy", null)));
            publish(admin.post("/restaurants", admin.restaurantJson(word + " " + i + " restaurant", "cafe", null)));
        }
        long forThree = countQueries("/api/v1/places?size=3&q=" + word);
        long forNine = countQueries("/api/v1/places?size=9&q=" + word);

        assertThat(forNine).isEqualTo(forThree);
    }

    private void publish(MvcTestResult draft) {
        assertThat(admin.post("/places/" + created(draft).id() + "/publish", null)).hasStatusOk();
    }

    private long countQueries(String uri) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        assertThat(mvc.get().uri(uri)).hasStatusOk();
        long queries = statistics.getPrepareStatementCount();
        statistics.setStatisticsEnabled(false);
        return queries;
    }

    private List<String> slugs(String query) {
        List<String> slugs = new ArrayList<>();
        int pages;
        int page = 0;
        do {
            MvcTestResult result = mvc.get().uri("/api/v1/places?size=50&page=" + page + "&" + query).exchange();
            assertThat(result).as(query).hasStatusOk();
            String json = TestBrowser.body(result);
            slugs.addAll(JsonPath.<List<String>>read(json, "$.items[*].slug"));
            pages = JsonPath.read(json, "$.totalPages");
            page++;
        } while (page < pages);
        return slugs;
    }

    private static void expectProblemWith(String field, MvcTestResult result) {
        assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly(field);
    }
}
