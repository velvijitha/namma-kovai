package com.nammakovai.myplaces;

import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestAdmin.CreatedPlace;
import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestBrowser.Login;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

/** Saved places and recently viewed places: the two lists only their owner can see. */
@IntegrationTest
class MyPlacesTests {

    private static final String FAVOURITES = "/api/v1/users/me/favourites";
    private static final String VIEWED = "/api/v1/users/me/recently-viewed";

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
    void savesAndRemovesPlacesOfEveryKind() {
        int temple = admin.publishedDestination().id();
        int cafe = admin.publishedRestaurant().id();
        int hotel = admin.publishedListing(newName("Hotel"), "premium-hotels", null).id();
        List.of(temple, cafe, hotel).forEach(this::save);

        expectList(FAVOURITES, hotel, cafe, temple);
        assertThat(browser.get(FAVOURITES + "/ids", me.accessToken())).hasStatusOk()
                .bodyJson().extractingPath("$").asArray().containsExactlyInAnyOrder(temple, cafe, hotel);

        save(temple); // Once more: no error, no second entry, and it does not jump to the top.
        expectList(FAVOURITES, hotel, cafe, temple);

        for (int attempt = 0; attempt < 2; attempt++) {
            assertThat(browser.delete(FAVOURITES + "/" + cafe, me.accessToken())).hasStatus(204);
        }
        expectList(FAVOURITES, hotel, temple);
    }

    @Test
    void recentlyViewedShowsEachPlaceOnceWithTheLastOnTop() {
        int first = admin.publishedDestination().id();
        int second = admin.publishedDestination().id();
        view(first);
        view(second);
        expectList(VIEWED, second, first);

        view(first);
        expectList(VIEWED, first, second);
        assertThat(viewCount(first)).isEqualTo(2);
        assertThat(viewCount(second)).isEqualTo(1);
    }

    @Test
    void everyoneHasTheirOwnLists() {
        int place = admin.publishedDestination().id();
        Login other = browser.registerNewUser();
        save(place);
        view(place);

        for (String list : List.of(FAVOURITES, VIEWED)) {
            assertThat(browser.get(list, other.accessToken())).hasStatusOk()
                    .bodyJson().extractingPath("$.totalItems").isEqualTo(0);
        }
        // What the other user removes or clears is only their own.
        assertThat(browser.delete(FAVOURITES + "/" + place, other.accessToken())).hasStatus(204);
        assertThat(browser.delete(VIEWED, other.accessToken())).hasStatus(204);
        expectList(FAVOURITES, place);
        expectList(VIEWED, place);
    }

    @Test
    void clearingTheHistoryDeletesItButKeepsSavedPlaces() {
        int place = admin.publishedDestination().id();
        save(place);
        view(place);

        assertThat(browser.delete(VIEWED, me.accessToken())).hasStatus(204);

        expectList(VIEWED);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM place_views WHERE user_id = ?", Integer.class,
                me.userId())).as("really deleted, not only hidden").isZero();
        expectList(FAVOURITES, place);
    }

    @Test
    void visitorsMustLogIn() {
        int place = admin.publishedDestination().id();

        assertThat(browser.get(FAVOURITES, null)).hasStatus(401);
        assertThat(browser.get(FAVOURITES + "/ids", null)).hasStatus(401);
        assertThat(browser.put(FAVOURITES + "/" + place, null, null)).hasStatus(401);
        assertThat(browser.delete(FAVOURITES + "/" + place, null)).hasStatus(401);
        assertThat(browser.get(VIEWED, null)).hasStatus(401);
        assertThat(browser.post(VIEWED + "/" + place, null, null)).hasStatus(401);
        assertThat(browser.delete(VIEWED, null)).hasStatus(401);
    }

    @Test
    void onlyPublishedPlacesCanBeUsed() {
        int draft = admin.draftDestination(newName("Draft")).id();

        for (Object id : List.of(draft, 999_999)) {
            assertThat(browser.put(FAVOURITES + "/" + id, me.accessToken(), null)).hasStatus(404);
            assertThat(browser.post(VIEWED + "/" + id, me.accessToken(), null)).hasStatus(404);
        }
        assertThat(browser.put(FAVOURITES + "/abc", me.accessToken(), null)).hasStatus(400);
        expectList(FAVOURITES);
        expectList(VIEWED);
    }

    @Test
    void archivedPlacesDisappearAndComeBack() {
        CreatedPlace place = admin.publishedDestination();
        save(place.id());
        view(place.id());

        assertThat(admin.post("/places/" + place.id() + "/archive", null)).hasStatusOk();
        expectList(FAVOURITES);
        expectList(VIEWED);
        assertThat(browser.get(FAVOURITES + "/ids", me.accessToken())).bodyJson().extractingPath("$")
                .asArray().isEmpty();

        assertThat(admin.post("/places/" + place.id() + "/restore", null)).hasStatusOk();
        assertThat(admin.post("/places/" + place.id() + "/publish", null)).hasStatusOk();
        expectList(FAVOURITES, place.id());
        expectList(VIEWED, place.id());
    }

    @Test
    void longListsComeInPages() {
        int first = admin.publishedDestination().id();
        int second = admin.publishedDestination().id();
        save(first);
        save(second);

        var lastPage = browser.get(FAVOURITES + "?size=1&page=1", me.accessToken());
        assertThat(lastPage).bodyJson().extractingPath("$.items[*].id").asArray().containsExactly(first);
        assertThat(lastPage).bodyJson().extractingPath("$.totalItems").isEqualTo(2);
        assertThat(lastPage).bodyJson().extractingPath("$.totalPages").isEqualTo(2);
        assertThat(browser.get(FAVOURITES + "?size=51", me.accessToken())).hasStatus(400);
    }

    /** A double click, or the same page opened in several tabs. */
    @Test
    void manyRequestsAtOnceLeaveOneRow() throws Exception {
        int place = admin.publishedDestination().id();
        int requests = 8;
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> answers = new ArrayList<>();
        try (ExecutorService threads = Executors.newFixedThreadPool(requests * 2)) {
            for (int i = 0; i < requests; i++) {
                answers.add(threads.submit(() -> sendAt(start, HttpMethod.POST, VIEWED + "/" + place)));
                answers.add(threads.submit(() -> sendAt(start, HttpMethod.PUT, FAVOURITES + "/" + place)));
            }
            start.countDown();
            for (Future<Integer> answer : answers) {
                assertThat(answer.get()).isEqualTo(204);
            }
        }
        assertThat(viewCount(place)).as("no view is lost").isEqualTo(requests);
        expectList(VIEWED, place);
        expectList(FAVOURITES, place);
    }

    private int sendAt(CountDownLatch start, HttpMethod method, String uri) throws InterruptedException {
        start.await();
        return browser.send(method, uri, me.accessToken(), null).getResponse().getStatus();
    }

    private void save(int placeId) {
        assertThat(browser.put(FAVOURITES + "/" + placeId, me.accessToken(), null)).hasStatus(204);
    }

    private void view(int placeId) {
        assertThat(browser.post(VIEWED + "/" + placeId, me.accessToken(), null)).hasStatus(204);
    }

    private int viewCount(int placeId) {
        return jdbc.queryForObject("SELECT view_count FROM place_views WHERE user_id = ? AND place_id = ?",
                Integer.class, me.userId(), placeId);
    }

    /** Exactly these places, in this order. */
    private void expectList(String uri, Integer... placeIds) {
        assertThat(browser.get(uri, me.accessToken())).hasStatusOk()
                .bodyJson().extractingPath("$.items[*].id").asArray().containsExactly((Object[]) placeIds);
    }
}
