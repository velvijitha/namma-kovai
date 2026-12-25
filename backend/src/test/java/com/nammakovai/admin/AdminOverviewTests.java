package com.nammakovai.admin;

import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestAdmin.CreatedPlace;
import com.nammakovai.support.TestBrowser;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** All tests share one database, so these compare the numbers before and after a change. */
@IntegrationTest
class AdminOverviewTests {

    @Autowired
    private TestBrowser browser;

    @Autowired
    private TestAdmin admin;

    @Test
    void countsWhatWaitsAndWhatIsPublic() {
        String before = overview();

        admin.draftDestination(newName("Draft"));
        CreatedPlace school = admin.publishedListing(newName("School"), "schools", null);
        String visitor = browser.registerNewUser().accessToken();
        assertThat(browser.post("/api/v1/submissions", visitor, """
                {"type": "PLACE_CORRECTION", "placeSlug": "%s", "message": "The school has moved.",
                 "evidenceUrl": "https://example.test/proof"}""".formatted(school.slug()))).hasStatus(201);
        assertThat(browser.post("/api/v1/places/" + school.id() + "/reviews", visitor, "{\"rating\": 4}"))
                .hasStatus(201);
        assertThat(browser.put("/api/v1/users/me/favourites/" + school.id(), visitor, null)).hasStatus(204);

        String after = overview();
        for (String number : List.of("$.waiting.draftPlaces", "$.waiting.suggestions", "$.totals.places",
                "$.totals.users", "$.totals.newUsers", "$.totals.reviews", "$.totals.newReviews", "$.totals.saves")) {
            assertThat(read(after, number)).as(number).isEqualTo(read(before, number) + 1);
        }
        assertThat((Object) JsonPath.read(after, "$.waiting.oldestSuggestion")).isNotNull();
        assertThat(education(after, "listings")).isEqualTo(education(before, "listings") + 1);
        assertThat(education(after, "withPhoto")).as("no photo yet").isEqualTo(education(before, "withPhoto"));
        assertThat(education(after, "checked")).as("still needs verification").isEqualTo(education(before, "checked"));
    }

    @Test
    void archivingMovesAPlaceFromOneNumberToTheOther() {
        CreatedPlace place = admin.publishedDestination();
        String before = overview();

        assertThat(admin.post("/places/" + place.id() + "/archive", null)).hasStatusOk();

        String after = overview();
        assertThat(read(after, "$.totals.places")).isEqualTo(read(before, "$.totals.places") - 1);
        assertThat(read(after, "$.totals.archivedPlaces")).isEqualTo(read(before, "$.totals.archivedPlaces") + 1);
    }

    /** Four people beat anything the other tests save or open, so this place must be in both lists. */
    @Test
    void popularPlacesCountPeopleAndNameNobody() {
        CreatedPlace place = admin.publishedRestaurant();
        for (int person = 0; person < 4; person++) {
            String token = browser.registerNewUser().accessToken();
            for (int visit = 0; visit < 2; visit++) {
                assertThat(browser.post("/api/v1/users/me/recently-viewed/" + place.id(), token, null)).hasStatus(204);
            }
            assertThat(browser.put("/api/v1/users/me/favourites/" + place.id(), token, null)).hasStatus(204);
        }

        String overview = overview();
        for (String list : List.of("mostOpened", "mostSaved")) {
            List<Map<String, Object>> found = JsonPath.read(overview, "$." + list + "[?(@.id == " + place.id() + ")]");
            assertThat(found).as(list).hasSize(1);
            assertThat(found.getFirst()).containsOnlyKeys("id", "name", "people").containsEntry("people", 4);
        }
        assertThat(overview).doesNotContain("@test.example").doesNotContain("Test User");
    }

    private String overview() {
        var result = admin.get("/overview");
        assertThat(result).hasStatusOk();
        return TestBrowser.body(result);
    }

    private static int read(String json, String path) {
        return JsonPath.read(json, path);
    }

    private static int education(String json, String number) {
        List<Integer> found = JsonPath.read(json, "$.sections[?(@.section == 'EDUCATION')]." + number);
        return found.isEmpty() ? 0 : found.getFirst();
    }
}
