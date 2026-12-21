package com.nammakovai.place;

import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestAdmin.CreatedPlace;
import com.nammakovai.support.TestBrowser;
import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** What visitors can and cannot see. */
@IntegrationTest
class PlacePagesTests {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestAdmin admin;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void visitorsOnlySeePublishedPlaces() {
        CreatedPlace place = admin.draftDestination(newName("Status"));
        String page = "/api/v1/places/" + place.slug();

        assertThat(mvc.get().uri(page)).as("draft").hasStatus(404);
        assertThat(allSlugs("/api/v1/destinations")).doesNotContain(place.slug());

        assertThat(admin.post("/places/" + place.id() + "/publish", null)).hasStatusOk();
        assertThat(mvc.get().uri(page)).as("published").hasStatusOk();
        assertThat(allSlugs("/api/v1/destinations")).contains(place.slug());

        assertThat(admin.post("/places/" + place.id() + "/archive", null)).hasStatusOk();
        assertThat(mvc.get().uri(page)).as("archived").hasStatus(404);
        assertThat(allSlugs("/api/v1/destinations")).doesNotContain(place.slug());

        assertThat(admin.post("/places/" + place.id() + "/restore", null)).hasStatusOk();
        assertThat(mvc.get().uri(page)).as("restored, so a draft again").hasStatus(404);
    }

    @Test
    void destinationPageShowsItsOwnFieldsAndNoGuesses() {
        MvcTestResult page = mvc.get().uri("/api/v1/places/" + admin.publishedDestination().slug()).exchange();

        assertThat(page).hasStatusOk();
        assertThat(page).bodyJson().extractingPath("$.type").isEqualTo("DESTINATION");
        assertThat(page).bodyJson().extractingPath("$.category.slug").isEqualTo("temples");
        assertThat(page).bodyJson().extractingPath("$.destination.hiddenGem").isEqualTo(true);
        assertThat(page).bodyJson().extractingPath("$.restaurant").isNull();
        // Unknown things are null. They are never 0 stars or an empty week.
        assertThat(page).bodyJson().extractingPath("$.averageRating").isNull();
        assertThat(page).bodyJson().extractingPath("$.openingHours").isNull();
        assertThat(page).bodyJson().extractingPath("$.verifiedOn").isNull();
    }

    @Test
    void restaurantPageShowsCuisinesAndPrice() {
        MvcTestResult page = mvc.get().uri("/api/v1/places/" + admin.publishedRestaurant().slug()).exchange();

        assertThat(page).hasStatusOk();
        assertThat(page).bodyJson().extractingPath("$.restaurant.cuisines[*].slug").asArray()
                .containsExactly("beverages", "kongu");
        assertThat(page).bodyJson().extractingPath("$.restaurant.priceLevel").isEqualTo(2);
        assertThat(page).bodyJson().extractingPath("$.restaurant.vegType").isEqualTo("PURE_VEG");
        assertThat(page).bodyJson().extractingPath("$.destination").isNull();
    }

    @Test
    void listsKeepKindsAndCategoriesApart() {
        String destination = admin.publishedDestination().slug();
        String cafe = admin.publishedRestaurant().slug();

        assertThat(allSlugs("/api/v1/destinations")).contains(destination).doesNotContain(cafe);
        assertThat(allSlugs("/api/v1/restaurants")).contains(cafe).doesNotContain(destination);
        assertThat(allSlugs("/api/v1/restaurants?category=cafe")).contains(cafe);
        assertThat(allSlugs("/api/v1/restaurants?category=street-food")).doesNotContain(cafe);
        assertThat(allSlugs("/api/v1/destinations?category=no-such-category")).isEmpty();
    }

    @Test
    void findsPlacesByNameOrAreaAndHiddenGems() {
        String slug = admin.publishedDestination().slug();
        String word = slug.substring(slug.length() - 8);

        assertThat(allSlugs("/api/v1/destinations?q=" + word.toUpperCase())).containsExactly(slug);
        assertThat(allSlugs("/api/v1/destinations?hiddenGem=true&q=" + word)).containsExactly(slug);
        assertThat(allSlugs("/api/v1/destinations?hiddenGem=false&q=" + word)).isEmpty();
        assertThat(allSlugs("/api/v1/restaurants?q=" + word)).isEmpty();
        // % and _ are wildcards in SQL. Here they must be plain characters.
        assertThat(allSlugs("/api/v1/destinations?q=%25")).isEmpty();
        assertThat(allSlugs("/api/v1/destinations?q=_")).isEmpty();
        assertThat(mvc.get().uri("/api/v1/destinations?q=" + "x".repeat(61))).hasStatus(400);
    }

    @Test
    void pagesNeitherRepeatNorSkipPlaces() {
        for (int i = 0; i < 3; i++) {
            admin.publishedDestination();
        }
        List<String> slugs = allSlugs("/api/v1/destinations?size=2");

        assertThat(slugs).hasSizeGreaterThanOrEqualTo(3).doesNotHaveDuplicates();
        assertThat(new HashSet<>(slugs)).isEqualTo(new HashSet<>(allSlugs("/api/v1/destinations?size=50")));
    }

    @Test
    void pageSizeHasLimits() {
        for (String query : List.of("size=51", "size=0", "page=-1", "size=abc")) {
            assertThat(mvc.get().uri("/api/v1/destinations?" + query)).as(query).hasStatus(400);
        }
    }

    /** The "N+1 problem": a list that runs extra queries for every single place gets slower and slower. */
    @Test
    void longerListsDoNotNeedMoreQueries() {
        for (int i = 0; i < 6; i++) {
            admin.publishedRestaurant();
        }
        long queriesForTwo = countQueries("/api/v1/restaurants?size=2");
        long queriesForSix = countQueries("/api/v1/restaurants?size=6");

        assertThat(queriesForSix).isEqualTo(queriesForTwo);
    }

    private long countQueries(String uri) {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();
        assertThat(mvc.get().uri(uri)).hasStatusOk();
        long queries = statistics.getPrepareStatementCount();
        statistics.setStatisticsEnabled(false);
        assertThat(queries).isPositive();
        return queries;
    }

    private List<String> allSlugs(String uri) {
        List<String> slugs = new ArrayList<>();
        int pages;
        int page = 0;
        do {
            MvcTestResult result = mvc.get().uri(uri + (uri.contains("?") ? "&" : "?") + "page=" + page).exchange();
            assertThat(result).hasStatusOk();
            String json = TestBrowser.body(result);
            slugs.addAll(JsonPath.<List<String>>read(json, "$.items[*].slug"));
            pages = JsonPath.read(json, "$.totalPages");
            page++;
        } while (page < pages);
        return slugs;
    }
}
