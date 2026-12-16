package com.nammakovai.review;

import static com.nammakovai.support.TestAdmin.newName;
import static com.nammakovai.support.TestBrowser.body;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.place.OpeningSlot;
import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceRepository;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestAdmin.CreatedPlace;
import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestBrowser.Login;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Writing reviews, moderating them, and keeping the rating right in every case. */
@IntegrationTest
class ReviewTests {

    @Autowired
    private TestBrowser browser;

    @Autowired
    private TestAdmin admin;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PlaceRepository places;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private CreatedPlace place;
    private String placeReviews;

    @BeforeEach
    void publishAPlace() {
        place = admin.publishedDestination();
        placeReviews = "/api/v1/places/" + place.id() + "/reviews";
    }

    @Test
    void ratingFollowsEveryChange() {
        String anna = browser.registerNewUser().accessToken();
        String bala = browser.registerNewUser().accessToken();

        String annasReview = "/api/v1/reviews/" + post(anna, 5);
        post(bala, 2);
        expectRating(3.5, 2);

        assertThat(browser.put(annasReview, anna, "{\"rating\": 3, \"body\": \"Changed my mind\"}")).hasStatusOk();
        expectRating(2.5, 2);

        assertThat(browser.delete(annasReview, anna)).hasStatus(204);
        expectRating(2.0, 1);
        assertThat(browser.get(placeReviews, null)).bodyJson().extractingPath("$.totalItems").isEqualTo(1);
    }

    @Test
    void visitorsCanReadButNotWrite() {
        post(browser.registerNewUser().accessToken(), 4);

        MvcTestResult list = browser.get(placeReviews, null);
        assertThat(list).hasStatusOk().bodyJson().extractingPath("$.items[0].authorName").isEqualTo("Test User");
        // Only the name is public, not the account behind it.
        assertThat(body(list)).doesNotContain("@test.example").doesNotContain("authorId");
        assertThat(browser.post(placeReviews, null, "{\"rating\": 5}")).hasStatus(401);
    }

    @Test
    void oneReviewPerPersonAndPlace() {
        String user = browser.registerNewUser().accessToken();
        post(user, 4);

        assertThat(browser.post(placeReviews, user, "{\"rating\": 1}")).hasStatus(409)
                .bodyJson().extractingPath("$.detail").isEqualTo("You have already reviewed this place.");
        expectRating(4.0, 1);
    }

    @Test
    void nobodyElseCanChangeMyReview() {
        int review = post(browser.registerNewUser().accessToken(), 5);
        String uri = "/api/v1/reviews/" + review;

        for (String other : List.of(browser.registerNewUser().accessToken(), admin.token())) {
            assertThat(browser.put(uri, other, "{\"rating\": 1}")).hasStatus(403);
            assertThat(browser.delete(uri, other)).hasStatus(403);
        }
        assertThat(browser.delete(uri, null)).hasStatus(401);
        expectRating(5.0, 1);
    }

    @Test
    void onlyPublishedPlacesCanBeReviewed() {
        String user = browser.registerNewUser().accessToken();
        int draft = admin.draftDestination(newName("Draft")).id();

        assertThat(browser.post("/api/v1/places/" + draft + "/reviews", user, "{\"rating\": 5}")).hasStatus(404);
        assertThat(browser.get("/api/v1/places/" + draft + "/reviews", null)).hasStatus(404);
        assertThat(browser.post("/api/v1/places/999999/reviews", user, "{\"rating\": 5}")).hasStatus(404);
    }

    @Test
    void checksTheInput() {
        String user = browser.registerNewUser().accessToken();

        for (String json : List.of("{}", "{\"rating\": 0}", "{\"rating\": 6}", "{\"rating\": 4.5}",
                "{\"rating\": 5, \"body\": \"" + "x".repeat(2001) + "\"}",
                "{\"rating\": 5, \"title\": \"" + "x".repeat(101) + "\"}",
                "{\"rating\": 5, \"body\": \"zero byte \\u0000\"}")) {
            assertThat(browser.post(placeReviews, user, json).getResponse().getStatus()).as(json).isEqualTo(400);
        }
        expectRating(null, 0);
    }

    @Test
    void savesPlainTextOnly() {
        String user = browser.registerNewUser().accessToken();

        MvcTestResult result = browser.post(placeReviews, user, """
                {"rating": 5, "title": "<br>", "body": " I <3 it <script>alert(1)</script> அருமை "}""");

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.body").isEqualTo("I <3 it alert(1) அருமை");
        assertThat(result).bodyJson().extractingPath("$.title").isNull();
    }

    @Test
    void hiddenReviewsDisappearAndDoNotCount() {
        String author = browser.registerNewUser().accessToken();
        post(browser.registerNewUser().accessToken(), 4);
        int review = post(author, 1);
        String moderation = "/reviews/" + review;

        assertThat(admin.post(moderation + "/hide", "{\"reason\": \" \"}")).as("needs a reason").hasStatus(400);
        assertThat(admin.post(moderation + "/hide", "{\"reason\": \"Insults the staff\"}")).hasStatusOk();
        assertThat(admin.post(moderation + "/hide", "{\"reason\": \"Once more\"}")).hasStatus(409);
        expectRating(4.0, 1);
        assertThat(browser.get(placeReviews, null)).bodyJson().extractingPath("$.items[*].id").asArray()
                .doesNotContain(review);

        // The author sees what happened, but cannot get around it.
        MvcTestResult own = browser.get("/api/v1/users/me/reviews?placeId=" + place.id(), author);
        assertThat(own).bodyJson().extractingPath("$.items[0].status").isEqualTo("HIDDEN");
        assertThat(own).bodyJson().extractingPath("$.items[0].moderationReason").isEqualTo("Insults the staff");
        assertThat(browser.put("/api/v1/reviews/" + review, author, "{\"rating\": 5}")).hasStatus(409);
        assertThat(browser.delete("/api/v1/reviews/" + review, author)).hasStatus(409);
        assertThat(browser.post(placeReviews, author, "{\"rating\": 1}")).hasStatus(409);

        assertThat(admin.post(moderation + "/unhide", null)).hasStatusOk();
        assertThat(admin.post(moderation + "/unhide", null)).hasStatus(409);
        expectRating(2.5, 2);
        assertThat(admin.auditRows("REVIEW", review)).as("one hide, one unhide").isEqualTo(2);
        assertThat(admin.get("/audit-logs?entityType=REVIEW&entityId=" + review)).bodyJson()
                .extractingPath("$.items[1].after.moderationReason").isEqualTo("Insults the staff");
    }

    @Test
    void myReviewsAreOnlyMine() {
        String me = browser.registerNewUser().accessToken();
        post(browser.registerNewUser().accessToken(), 1);
        int mine = post(me, 5);

        assertThat(browser.get("/api/v1/users/me/reviews", me)).hasStatusOk()
                .bodyJson().extractingPath("$.items[*].id").asArray().containsExactly(mine);
    }

    /** A review arrives in the short moment between loading a place and saving it. */
    @Test
    void savingAPlaceDoesNotEraseNewRatings() {
        String user = browser.registerNewUser().accessToken();

        new TransactionTemplate(transactionManager).executeWithoutResult(transaction -> {
            Place loadedBefore = places.findById((long) place.id()).orElseThrow();
            CompletableFuture.runAsync(() -> post(user, 5)).join(); // another thread, so another transaction
            loadedBefore.setOpeningHours(List.of(new OpeningSlot(DayOfWeek.MONDAY, LocalTime.NOON, LocalTime.MIDNIGHT)),
                    "Test data", LocalDate.of(2026, 1, 1));
        });

        expectRating(5.0, 1);
    }

    // ---- Many requests at the same moment ----------------------------------

    @Test
    void manyPeopleReviewingAtOnceAllCount() throws Exception {
        List<Callable<MvcTestResult>> requests = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Login user = browser.registerNewUser();
            int rating = i % 5 + 1;
            requests.add(() -> browser.post(placeReviews, user.accessToken(), "{\"rating\": " + rating + "}"));
        }

        assertThat(statusesOf(requests)).containsOnly(201);
        expectRating(2.6, 8); // 1+2+3+4+5+1+2+3 = 21, divided by 8
    }

    @Test
    void doubleClicksCountOnce() throws Exception {
        String user = browser.registerNewUser().accessToken();

        assertThat(statusesOf(repeat(() -> browser.post(placeReviews, user, "{\"rating\": 3}"))))
                .containsOnlyOnce(201).containsOnly(201, 409);
        expectRating(3.0, 1);

        String uri = "/api/v1/reviews/" + ownReviewId(user);
        assertThat(statusesOf(repeat(() -> browser.put(uri, user, "{\"rating\": 5}")))).containsOnly(200);
        expectRating(5.0, 1);

        assertThat(statusesOf(repeat(() -> admin.post(uri.replace("/api/v1", "") + "/hide",
                "{\"reason\": \"Clicked twice\"}")))).containsOnlyOnce(200).containsOnly(200, 409);
        expectRating(null, 0);
        assertThat(admin.post(uri.replace("/api/v1", "") + "/unhide", null)).hasStatusOk();

        assertThat(statusesOf(repeat(() -> browser.delete(uri, user)))).containsOnlyOnce(204).containsOnly(204, 404);
        expectRating(null, 0);
    }

    private static List<Callable<MvcTestResult>> repeat(Callable<MvcTestResult> request) {
        return List.of(request, request, request, request, request, request);
    }

    /** Holds all threads back until every one is ready, then lets them go together. */
    private static List<Integer> statusesOf(List<Callable<MvcTestResult>> requests) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        try (ExecutorService threads = Executors.newFixedThreadPool(requests.size())) {
            List<Future<Integer>> results = requests.stream().map(request -> threads.submit(() -> {
                start.await();
                return request.call().getResponse().getStatus();
            })).toList();
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : results) {
                statuses.add(result.get());
            }
            return statuses;
        }
    }

    // ---- Helpers -----------------------------------------------------------

    private int post(String token, int rating) {
        MvcTestResult result = browser.post(placeReviews, token,
                "{\"rating\": " + rating + ", \"body\": \"Test review\"}");
        assertThat(result).hasStatus(201);
        return JsonPath.read(body(result), "$.id");
    }

    private int ownReviewId(String token) {
        return JsonPath.read(body(browser.get("/api/v1/users/me/reviews", token)), "$.items[0].id");
    }

    /** Checks what visitors see, and that the stored numbers match the real reviews. */
    private void expectRating(Double average, int count) {
        MvcTestResult page = browser.get("/api/v1/places/" + place.slug(), null);
        assertThat(page).bodyJson().extractingPath("$.averageRating").isEqualTo(average);
        assertThat(page).bodyJson().extractingPath("$.reviewCount").isEqualTo(count);
        assertThat(jdbc.queryForObject("""
                SELECT p.rating_sum = coalesce(sum(r.rating), 0) AND p.review_count = count(r.id)
                FROM places p LEFT JOIN reviews r ON r.place_id = p.id AND r.status = 'VISIBLE'
                WHERE p.id = ? GROUP BY p.id""", Boolean.class, place.id())).isTrue();
    }
}
