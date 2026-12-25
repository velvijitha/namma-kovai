package com.nammakovai.myplaces;

import static com.nammakovai.support.TestAdmin.created;
import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestAdmin.CreatedPlace;
import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestBrowser.Login;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Recommendations and the search history of one user. */
@IntegrationTest
class ForMeTests {

    private static final String PICKS = "/api/v1/users/me/recommendations";
    private static final String SEARCHES = "/api/v1/users/me/searches";

    @Autowired
    private TestBrowser browser;

    @Autowired
    private TestAdmin admin;

    @Autowired
    private JdbcTemplate jdbc;

    private Login me;

    @BeforeEach
    void logIn() {
        me = browser.registerNewUser();
    }

    @Test
    void picksPlacesLikeTheOnesTheUserLikes() {
        String chain = newName("Chain");
        List<CreatedPlace> liked = List.of(eatery(chain, "kalapatti"), eatery(newName("Liked"), "kalapatti"),
                eatery(newName("Liked"), "kalapatti"));
        String best = eatery(newName("Best"), "kalapatti").slug();
        String elsewhere = eatery(newName("Elsewhere"), "ukkadam").slug();
        String sameChain = eatery(chain, "kalapatti").slug();
        String closed = eatery(newName("Closed"), "kalapatti", ", \"closure\": \"PERMANENTLY_CLOSED\"").slug();
        String hospital = admin.publishedListing(newName("Hospital"), "eye-care", "kalapatti").slug();

        save(liked.get(0));
        save(liked.get(1));
        assertThat(picks()).as("two places are not enough to know somebody").isEmpty();

        save(liked.get(2));
        assertThat(picks()).startsWith(best).contains(elsewhere).hasSizeLessThanOrEqualTo(RecommendationService.LIMIT)
                .doesNotContain(sameChain, closed, hospital)
                .doesNotContainAnyElementsOf(liked.stream().map(CreatedPlace::slug).toList());
        List<String> because = JsonPath.read(TestBrowser.body(browser.get(PICKS, me.accessToken())), "$[0].because");
        assertThat(because).hasSize(2).contains("Kalapatti");
    }

    @Test
    void aBadReviewIsNoSignOfInterestAndHealthIsNeverUsed() {
        CreatedPlace bad = eatery(newName("Bad"), "podanur");
        save(eatery(newName("Good"), "podanur"));
        save(eatery(newName("Good"), "podanur"));
        eatery(newName("Candidate"), "podanur");
        save(bad);
        assertThat(picks()).isNotEmpty();

        // Saved (+3) but reviewed with one star (-5): only two liked places are left.
        assertThat(browser.post("/api/v1/places/" + bad.id() + "/reviews", me.accessToken(), "{\"rating\": 1}"))
                .hasStatus(201);
        assertThat(picks()).isEmpty();

        for (int i = 0; i < 3; i++) {
            save(admin.publishedListing(newName("Clinic"), "eye-care", "podanur"));
        }
        assertThat(picks()).isEmpty();
    }

    @Test
    void picksBarsOnlyForPeopleWhoLikeBars() {
        for (int i = 0; i < 3; i++) {
            save(eatery(newName("Tiffin"), "neelambur"));
        }
        eatery(newName("Another"), "neelambur");
        String bar = eatery("restobar", newName("Bar"), "neelambur", "").slug();
        assertThat(picks()).isNotEmpty().doesNotContain(bar);

        save(eatery("restobar", newName("Bar"), "neelambur", ""));
        assertThat(picks()).contains(bar);
    }

    @Test
    void openedPlacesCountAndOthersSeeNothingOfIt() {
        for (int i = 0; i < 3; i++) {
            int id = eatery(newName("Opened"), "vadavalli").id();
            assertThat(browser.post("/api/v1/users/me/recently-viewed/" + id, me.accessToken(), null)).hasStatus(204);
        }
        String pick = eatery(newName("Pick"), "vadavalli").slug();

        assertThat(picks()).startsWith(pick);
        assertThat(browser.get(PICKS, browser.registerNewUser().accessToken())).hasStatusOk()
                .bodyJson().extractingPath("$").asArray().isEmpty();
    }

    @Test
    void remembersTheLastSearchesOnce() {
        for (String text : List.of("Biryani", "  Filter   Coffee ", "psg", "BIRYANI")) {
            search(text);
        }
        assertThat(searches(me)).containsExactly("biryani", "psg", "filter coffee");
        assertThat(searches(browser.registerNewUser())).isEmpty();
        assertThat(rows()).isEqualTo(3);

        assertThat(browser.delete(SEARCHES, me.accessToken())).hasStatus(204);
        assertThat(searches(me)).isEmpty();
        assertThat(rows()).as("really deleted, not only hidden").isZero();
    }

    @Test
    void keepsOnlyTheNewestSearches() {
        for (int i = 1; i <= SearchHistoryService.KEPT + 2; i++) {
            search("word" + i);
        }
        assertThat(rows()).isEqualTo(SearchHistoryService.KEPT);
        assertThat(searches(me)).hasSize(SearchHistoryService.SHOWN).startsWith("word32", "word31");
    }

    @Test
    void checksTheInputAndNeedsALogin() {
        for (String json : List.of("{}", "{\"query\": \"  \"}", "{\"query\": \"" + "x".repeat(61) + "\"}")) {
            assertThat(browser.post(SEARCHES, me.accessToken(), json)).as(json).hasStatus(400);
        }
        assertThat(browser.get(PICKS, null)).hasStatus(401);
        assertThat(browser.get(SEARCHES, null)).hasStatus(401);
        assertThat(browser.post(SEARCHES, null, "{\"query\": \"psg\"}")).hasStatus(401);
        assertThat(browser.delete(SEARCHES, null)).hasStatus(401);
    }

    private CreatedPlace eatery(String name, String area) {
        return eatery(name, area, "");
    }

    private CreatedPlace eatery(String name, String area, String more) {
        return eatery("cloud-kitchen", name, area, more);
    }

    private CreatedPlace eatery(String category, String name, String area, String more) {
        CreatedPlace place = created(admin.post("/restaurants", admin.restaurantJson(name, category, null)
                .replace("\"source\": \"Test data\"",
                        "\"areaId\": " + admin.areaId(area) + ", \"source\": \"Test data\"" + more)));
        assertThat(admin.post("/places/" + place.id() + "/publish", null)).hasStatusOk();
        return place;
    }

    private void save(CreatedPlace place) {
        assertThat(browser.put("/api/v1/users/me/favourites/" + place.id(), me.accessToken(), null)).hasStatus(204);
    }

    private List<String> picks() {
        var result = browser.get(PICKS, me.accessToken());
        assertThat(result).hasStatusOk();
        return JsonPath.read(TestBrowser.body(result), "$[*].place.slug");
    }

    private void search(String text) {
        assertThat(browser.post(SEARCHES, me.accessToken(), "{\"query\": \"" + text + "\"}")).hasStatus(204);
    }

    private List<String> searches(Login login) {
        return JsonPath.read(TestBrowser.body(browser.get(SEARCHES, login.accessToken())), "$");
    }

    private int rows() {
        return jdbc.queryForObject("SELECT count(*) FROM search_history WHERE user_id = ?", Integer.class, me.userId());
    }
}
