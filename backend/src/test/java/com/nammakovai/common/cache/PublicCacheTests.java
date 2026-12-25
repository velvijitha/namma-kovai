package com.nammakovai.common.cache;

import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestAdmin.CreatedPlace;
import com.nammakovai.support.TestBrowser;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Set;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.core.type.TypeReference;

/** The cache together with the real Redis and the real database. */
@IntegrationTest
class PublicCacheTests {

    private static final TypeReference<String> TEXT = new TypeReference<>() {
    };

    @Autowired
    private TestBrowser browser;

    @Autowired
    private TestAdmin admin;

    @Autowired
    private PublicCache cache;

    @Autowired
    private StringRedisTemplate redis;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Test
    void theSecondVisitorGetsTheSameAnswerWithoutTheDatabase() {
        String cafe = admin.publishedRestaurant().slug();
        String temple = admin.publishedDestination().slug();

        for (String address : List.of("/places?section=FOOD", "/places?category=temples&sort=NEWEST&size=3",
                "/places/" + cafe, "/places/" + temple, "/destinations", "/restaurants", "/cuisines", "/categories",
                "/categories?section=FOOD", "/areas", "/areas/peelamedu", "/events", "/events?when=PAST",
                "/places/filter-options?section=FOOD")) {
            String first = body(address);
            Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
            statistics.setStatisticsEnabled(true);
            statistics.clear();
            String second = body(address);
            long queries = statistics.getPrepareStatementCount();
            statistics.setStatisticsEnabled(false);

            assertThat(second).as(address).isEqualTo(first);
            assertThat(queries).as(address).isZero();
        }
    }

    @Test
    void aChangeByAnAdminIsVisibleAtOnce() {
        CreatedPlace place = admin.draftDestination(newName("Before"));
        String list = "/places?category=temples&sort=NEWEST";
        assertThat(body(list)).doesNotContain(place.slug());

        assertThat(admin.post("/places/" + place.id() + "/publish", null)).hasStatusOk();
        assertThat(body(list)).contains(place.slug());
        assertThat(body("/places/" + place.slug())).contains("Before");

        assertThat(admin.put("/destinations/" + place.id(),
                admin.destinationJson("After the change", "temples", place.version() + 1))).hasStatusOk();
        assertThat(body("/places/" + place.slug())).contains("After the change").doesNotContain("Before");

        assertThat(admin.post("/places/" + place.id() + "/archive", null)).hasStatusOk();
        assertThat(body(list)).doesNotContain(place.slug());
        assertThat(browser.get("/api/v1/places/" + place.slug(), null)).hasStatus(404);
    }

    @Test
    void aNewReviewChangesTheStarsAtOnce() {
        CreatedPlace place = admin.publishedDestination();
        assertThat(body("/places/" + place.slug())).contains("\"reviewCount\":0");

        assertThat(browser.post("/api/v1/places/" + place.id() + "/reviews", browser.registerNewUser().accessToken(),
                "{\"rating\": 4}")).hasStatus(201);

        assertThat(body("/places/" + place.slug())).contains("\"averageRating\":4.0").contains("\"reviewCount\":1");
    }

    /** Somebody reads the old data, and before it is stored, an admin saves a change. */
    @Test
    void anAnswerThatIsAlreadyOldWhenItArrivesIsNeverShown() {
        String question = newName("race");
        assertThat(cache.get("test", question, TEXT, () -> {
            cache.clear();
            return "old";
        })).isEqualTo("old");

        assertThat(cache.get("test", question, TEXT, () -> "new")).isEqualTo("new");
    }

    @Test
    void onlyAnswersForEverybodyAreStoredAndTheyExpire() {
        String word = newName("Private").substring(8);
        body("/places?q=" + word);
        body("/places?lat=11.0123&lng=76.9876");
        body("/places?section=STAYS");

        Set<String> keys = redis.keys("namma-kovai:*");
        assertThat(keys).noneMatch(key -> key.contains(word)).noneMatch(key -> key.contains("11.0123"))
                .anyMatch(key -> key.contains("STAYS"));
        for (String key : keys) {
            if (key.contains("STAYS")) {
                assertThat(redis.getExpire(key)).isBetween(1L, PublicCache.TIME_TO_LIVE.toSeconds());
            }
        }
    }

    private String body(String address) {
        var result = browser.get("/api/v1" + address, null);
        assertThat(result).as(address).hasStatusOk();
        return TestBrowser.body(result);
    }
}
