package com.nammakovai.place;

import static com.nammakovai.support.TestAdmin.created;
import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestAdmin.CreatedPlace;
import com.nammakovai.support.TestBrowser;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Searching word by word, the orders, "near me" and the help with typing mistakes. */
@IntegrationTest
class PlaceSearchTests {

    @Autowired
    private TestBrowser browser;

    @Autowired
    private TestAdmin admin;

    @Autowired
    private JdbcTemplate jdbc;

    /** A made-up word that only the places of one test have, so other tests cannot disturb it. */
    private String mark;

    @BeforeEach
    void inventAWord() {
        mark = "m" + newName("x").substring(2); // starts with a letter, so sorting by name is predictable
    }

    @Test
    void everyWordMayBeFoundSomewhereElse() {
        String cafe = restaurant("Lakshmi " + mark, "food-court", "peelamedu", 11.02, 77.0, 2);

        for (String search : List.of("lakshmi " + mark, mark + " lakshmi", mark + " peelamedu", "kongu " + mark,
                "food court " + mark, "best lakshmi " + mark + " in Coimbatore", mark + " near me")) {
            assertThat(find("q=" + search)).as(search).containsExactly(cafe);
        }
        assertThat(find("q=" + mark + " gandhipuram")).isEmpty();
        assertThat(find("q=" + mark + " chinese")).isEmpty();
    }

    @Test
    void dotsAccentsAndSpellingsDoNotMatter() {
        String cafe = restaurant("Raja’s Kités Briyani – K.G. " + mark, "food-court", "rs-puram", 11.0, 76.95, 1);

        for (String search : List.of("rajas", "raja's", "kites", "KITÉS", "biryani", "biriyani", "kg", "K.G.",
                "rs puram", "R.S. Puram", "kités, biryani!")) {
            assertThat(find("q=" + search + " " + mark)).as(search).containsExactly(cafe);
        }
    }

    @Test
    void shortWordsMustStartAWordAndPluralsFindTheSingular() {
        String burgers = restaurant("Burgers Temple " + mark, "food-court", null, 11.0, 76.95, 1);

        assertThat(find("q=rs " + mark)).isEmpty();
        assertThat(find("q=bur " + mark)).containsExactly(burgers);
        assertThat(find("q=temples " + mark)).containsExactly(burgers);
    }

    @Test
    void theBestMatchComesFirst() {
        String contains = destination("Old " + mark + " Lake", 11.0, 76.9);
        String starts = destination(mark + " Lake View", 11.0, 76.9);
        String exact = destination(mark + " Lake", 11.0, 76.9);
        String description = created(admin.post("/destinations", admin.destinationJson("Aaa park", "parks-nature", null)
                .replace("\"source\"", "\"description\": \"A park beside the " + mark + " lake.\", \"source\""))).slug();
        publish(description);

        assertThat(find("q=" + mark + " lake")).containsExactly(exact, starts, contains, description);
        assertThat(find("q=" + mark + " lake&sort=NAME")).startsWith(description);
        assertThat(find("q=" + mark + " lake&sort=NEWEST")).containsExactly(description, exact, starts, contains);
    }

    @Test
    void nearestFirstWithinADistance() {
        String far = destination("Far " + mark, 11.10, 76.95);     // about 11 km to the north
        String near = destination("Near " + mark, 11.01, 76.95);   // about 1.1 km
        String here = destination("Here " + mark, 11.0, 76.95);
        String noPin = admin.publishedListing("Aaa no pin " + mark, "schools", null).slug();
        String point = "q=" + mark + "&lat=11.0&lng=76.95";

        assertThat(find("q=" + mark)).contains(noPin);
        assertThat(find(point + "&sort=NEAREST")).containsExactly(here, near, far);
        assertThat(find(point + "&within=5&sort=NEAREST")).containsExactly(here, near);
        assertThat(find(point + "&within=1.0")).containsExactly(here);
        // The corner of the square around the point is further away than its side.
        String corner = destination("Corner " + mark, 11.0085, 76.9585);
        assertThat(find(point + "&within=1.0")).containsExactly(here).doesNotContain(corner);
    }

    @Test
    void filtersByPriceAndRatingAndSortsByReviews() {
        String cheap = restaurant("Cheap " + mark, "food-court", null, 11.0, 76.95, 1);
        String dear = restaurant("Dear " + mark, "food-court", null, 11.0, 76.95, 4);
        String unknown = restaurant("Aaa unknown " + mark, "food-court", null, 11.0, 76.95, null);

        assertThat(find("q=" + mark + "&maxPrice=2")).containsExactly(cheap);
        assertThat(find("q=" + mark + "&maxPrice=4&sort=NAME")).containsExactly(cheap, dear);

        review(dear, 5, 5, 4);
        review(cheap, 5);
        // One review with 5 stars is less convincing than three with 4.7 on average.
        assertThat(find("q=" + mark + "&sort=RATING")).containsExactly(dear, cheap, unknown);
        assertThat(find("q=" + mark + "&minRating=5")).containsExactly(cheap);
        assertThat(find("q=" + mark + "&minRating=4&sort=NAME")).containsExactly(cheap, dear);

        String options = TestBrowser.body(browser.get("/api/v1/places/filter-options?section=FOOD", null));
        assertThat(JsonPath.<List<Integer>>read(options, "$.priceLevels")).contains(1, 4).isSorted();
        assertThat(JsonPath.<Integer>read(options, "$.reviewed")).isGreaterThanOrEqualTo(2);
    }

    @Test
    void refusesAPointThatIsNotComplete() {
        expectProblemWith("lng", "lat=11.0");
        expectProblemWith("lat", "lng=76.9");
        expectProblemWith("sort", "sort=NEAREST");
        expectProblemWith("within", "within=3");
        expectProblemWith("lat", "lat=91&lng=76.9");
        expectProblemWith("within", "lat=11&lng=76.9&within=500");
        expectProblemWith("maxPrice", "maxPrice=5");
        expectProblemWith("minRating", "minRating=0");
        expectProblemWith("sort", "sort=RANDOM");
        assertThat(browser.get("/api/v1/places?lat=NaN&lng=76.9", null)).hasStatus(400);
    }

    @Test
    void thePageAfterTheLastOneStillKnowsTheTotal() {
        destination("One " + mark, 11.0, 76.95);
        destination("Two " + mark, 11.0, 76.95);

        MvcTestResult result = browser.get("/api/v1/places?size=2&page=3&q=" + mark, null);
        assertThat(result).hasStatusOk().bodyJson().extractingPath("$.totalItems").isEqualTo(2);
        assertThat(result).bodyJson().extractingPath("$.items").asArray().isEmpty();
    }

    @Test
    void whatIsTypedIsNeverPartOfTheQuery() {
        for (String search : List.of("'; DROP TABLE places; --", "%", "_", "\\", "'", "\"", "!!!", ":q", "?")) {
            assertThat(find("q=" + search)).as(search).isEmpty();
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM places", Integer.class)).isPositive();
    }

    @Test
    void correctsTypingMistakesOnlyWhenItHelps() {
        String name = "Annapoorna" + mark.replaceAll("[0-9]", "z");
        restaurant(name, "food-court", "saravanampatti", 11.0, 76.95, 1);
        String typo = name.replace("nn", "n").toLowerCase();

        assertThat(correction(typo)).isEqualTo(name.toLowerCase());
        assertThat(correction(typo + " in sarvanampatti")).isEqualTo(name.toLowerCase() + " saravanampatti");
        assertThat(correction(name)).as("already right").isNull();
        assertThat(correction(name.substring(0, 12))).as("the beginning of a word is no mistake").isNull();
        assertThat(correction("qqqqwwww")).as("no idea").isNull();
        assertThat(correction(typo + " qqqqwwww")).as("no idea for one of the words").isNull();
        assertThat(browser.get("/api/v1/places/did-you-mean?q= ", null)).hasStatus(400);
        assertThat(browser.get("/api/v1/places/did-you-mean?q=" + "x".repeat(61), null)).hasStatus(400);
    }

    private String destination(String name, double latitude, double longitude) {
        String slug = created(admin.post("/destinations", at(admin.destinationJson(name, "waterfalls-dams", null),
                latitude, longitude))).slug();
        return publish(slug);
    }

    private String restaurant(String name, String category, String area, double latitude, double longitude, Integer price) {
        String json = at(admin.restaurantJson(name, category, null), latitude, longitude)
                .replace("\"priceLevel\": 2", "\"priceLevel\": " + price);
        if (area != null) {
            json = json.replace("\"source\"", "\"areaId\": " + admin.areaId(area) + ", \"source\"");
        }
        return publish(created(admin.post("/restaurants", json)).slug());
    }

    private static String at(String json, double latitude, double longitude) {
        return json.replace("11.0168", String.valueOf(latitude)).replace("76.9558", String.valueOf(longitude));
    }

    private String publish(String slug) {
        assertThat(admin.post("/places/" + id(slug) + "/publish", null)).hasStatusOk();
        return slug;
    }

    private int id(String slug) {
        return jdbc.queryForObject("SELECT id FROM places WHERE slug = ?", Integer.class, slug);
    }

    private void review(String slug, int... ratings) {
        for (int rating : ratings) {
            assertThat(browser.post("/api/v1/places/" + id(slug) + "/reviews",
                    browser.registerNewUser().accessToken(), "{\"rating\": " + rating + "}")).hasStatus(201);
        }
    }

    private List<String> find(String query) {
        MvcTestResult result = browser.get("/api/v1/places?size=50&" + query, null);
        assertThat(result).as(query).hasStatusOk();
        return JsonPath.read(TestBrowser.body(result), "$.items[*].slug");
    }

    private String correction(String search) {
        MvcTestResult result = browser.get("/api/v1/places/did-you-mean?q=" + search, null);
        assertThat(result).as(search).hasStatusOk();
        return JsonPath.read(TestBrowser.body(result), "$.text");
    }

    private void expectProblemWith(String field, String query) {
        assertThat(browser.get("/api/v1/places?" + query, null)).as(query).hasStatus(400)
                .bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
    }
}
