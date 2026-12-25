package com.nammakovai.submission;

import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestBrowser.Login;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** "Suggest an edit" and "Add a listing": visitors send, administrators review. */
@IntegrationTest
class SubmissionTests {

    private static final String SUBMISSIONS = "/api/v1/submissions";

    @Autowired
    private TestBrowser browser;

    @Autowired
    private TestAdmin admin;

    @Test
    void onlyLoggedInVisitorsCanSuggest() {
        String place = admin.publishedDestination().slug();
        assertThat(browser.post(SUBMISSIONS, null, correction(place, "The timings on the board have changed.")))
                .hasStatus(401);
        assertThat(browser.get(SUBMISSIONS + "/mine", null)).hasStatus(401);
    }

    @Test
    void aCorrectionIsSavedAndOnlyItsAuthorSeesIt() {
        Login author = browser.registerNewUser();
        Login someoneElse = browser.registerNewUser();
        String place = admin.publishedDestination().slug();

        MvcTestResult sent = browser.post(SUBMISSIONS, author.accessToken(),
                correction(place, "<b>The gate</b> now opens at 6 in the morning."));
        assertThat(sent).hasStatus(201);
        assertThat(sent).bodyJson().extractingPath("$.status").isEqualTo("PENDING");
        assertThat(sent).bodyJson().extractingPath("$.place.slug").isEqualTo(place);
        assertThat(sent).bodyJson().extractingPath("$.details.message")
                .as("HTML is removed").isEqualTo("The gate now opens at 6 in the morning.");
        assertThat(sent).bodyJson().extractingPath("$.userId").isNull();
        int id = JsonPath.read(TestBrowser.body(sent), "$.id");

        assertThat(browser.get(SUBMISSIONS + "/mine", author.accessToken())).hasStatusOk()
                .bodyJson().extractingPath("$[*].id").asArray().containsExactly(id);
        assertThat(browser.get(SUBMISSIONS + "/mine", someoneElse.accessToken())).hasStatusOk()
                .bodyJson().extractingPath("$.length()").isEqualTo(0);
    }

    @Test
    void aCorrectionMustBeAboutAPublicPlaceOrEvent() {
        String token = browser.registerNewUser().accessToken();
        String draft = admin.draftDestination(newName("Draft")).slug();

        assertThat(browser.post(SUBMISSIONS, token, correction("no-such-place", "This place does not exist at all.")))
                .hasStatus(404);
        assertThat(browser.post(SUBMISSIONS, token, correction(draft, "Drafts cannot be corrected by visitors.")))
                .hasStatus(404);
        assertThat(browser.post(SUBMISSIONS, token, """
                {"type": "EVENT_CORRECTION", "eventSlug": "no-such-event", "message": "The date is wrong here.",
                 "evidenceUrl": "https://example.test/event"}""")).hasStatus(404);
        expectProblemWith("placeSlug", browser.post(SUBMISSIONS, token, """
                {"type": "PLACE_CORRECTION", "message": "Something about some place.",
                 "evidenceUrl": "https://example.test/x"}"""));
    }

    @Test
    void checksEveryField() {
        String token = browser.registerNewUser().accessToken();
        String place = admin.publishedDestination().slug();

        expectProblemWith("message", browser.post(SUBMISSIONS, token, correction(place, "Too short")));
        expectProblemWith("message", browser.post(SUBMISSIONS, token,
                correction(place, "<p></p><p></p><p></p>")));
        expectProblemWith("evidenceUrl", browser.post(SUBMISSIONS, token,
                correction(place, "The phone number has changed.").replace("https://example.test/proof",
                        "javascript:alert(1)")));
        expectProblemWith("type", browser.post(SUBMISSIONS, token,
                correction(place, "Old kinds of suggestion are refused.").replace("PLACE_CORRECTION",
                        "NEW_RESTAURANT")));
        assertThat(browser.post(SUBMISSIONS, token, correction(place, "Unknown type here.")
                .replace("PLACE_CORRECTION", "PRANK"))).hasStatus(400);
    }

    @Test
    void aNewListingNeedsANameAndTheRightKindOfCategory() {
        String token = browser.registerNewUser().accessToken();
        long hospitals = admin.categoryId("LISTING", "hospitals");
        long hackathon = admin.categoryId("EVENT", "hackathon");

        expectProblemWith("name", browser.post(SUBMISSIONS, token, newListing("NEW_LISTING", "", hospitals)));
        expectProblemWith("categoryId", browser.post(SUBMISSIONS, token,
                newListing("NEW_LISTING", "Sample Clinic", hackathon)));
        expectProblemWith("categoryId", browser.post(SUBMISSIONS, token,
                newListing("NEW_EVENT", "Sample Hackathon", hospitals)));

        MvcTestResult sent = browser.post(SUBMISSIONS, token, newListing("NEW_LISTING", "Sample Clinic", hospitals));
        assertThat(sent).hasStatus(201);
        assertThat(sent).bodyJson().extractingPath("$.details.categoryName").isEqualTo("Multispeciality hospitals");
        assertThat(sent).bodyJson().extractingPath("$.details.area").isEqualTo("Peelamedu");
    }

    @Test
    void oneVisitorCannotFloodTheQueue() {
        String token = browser.registerNewUser().accessToken();
        long hospitals = admin.categoryId("LISTING", "hospitals");
        for (int i = 0; i < 10; i++) {
            assertThat(browser.post(SUBMISSIONS, token, newListing("NEW_LISTING", "Clinic " + i, hospitals)))
                    .hasStatus(201);
        }
        assertThat(browser.post(SUBMISSIONS, token, newListing("NEW_LISTING", "Clinic 11", hospitals)))
                .hasStatus(409);
    }

    @Test
    void administratorsApproveOrRejectEachSuggestionOnce() {
        Login author = browser.registerNewUser();
        long hospitals = admin.categoryId("LISTING", "hospitals");
        int first = id(browser.post(SUBMISSIONS, author.accessToken(), newListing("NEW_LISTING", "Clinic A", hospitals)));
        int second = id(browser.post(SUBMISSIONS, author.accessToken(), newListing("NEW_LISTING", "Clinic B", hospitals)));

        assertThat(admin.get("/submissions?size=50&page=0")).hasStatusOk();
        assertThat(browser.get("/api/v1/admin/submissions", author.accessToken())).as("citizen").hasStatus(403);
        assertThat(browser.post("/api/v1/admin/submissions/" + first + "/approve", author.accessToken(), null))
                .as("citizen").hasStatus(403);

        MvcTestResult approved = admin.post("/submissions/" + first + "/approve", """
                {"note": "Added to the hospital list."}""");
        assertThat(approved).hasStatusOk();
        assertThat(approved).bodyJson().extractingPath("$.status").isEqualTo("APPROVED");
        assertThat(approved).bodyJson().extractingPath("$.userId").isEqualTo(author.userId());
        assertThat(admin.post("/submissions/" + first + "/reject", null)).as("already decided").hasStatus(409);
        assertThat(admin.auditRows("SUBMISSION", first)).isEqualTo(1);

        assertThat(admin.post("/submissions/" + second + "/reject", """
                {"note": "We could not find this clinic."}""")).hasStatusOk()
                .bodyJson().extractingPath("$.status").isEqualTo("REJECTED");
        assertThat(admin.post("/submissions/999999/approve", null)).hasStatus(404);
        assertThat(admin.post("/submissions/" + second + "/approve", """
                {"note": "%s"}""".formatted("x".repeat(501)))).hasStatus(400);

        assertThat(browser.get(SUBMISSIONS + "/mine", author.accessToken())).hasStatusOk()
                .bodyJson().extractingPath("$[*].reviewerNote").asArray()
                .containsExactly("We could not find this clinic.", "Added to the hospital list.");
    }

    @Test
    void administratorsAreLedToTheEntryEvenWhenItIsHidden() {
        String author = browser.registerNewUser().accessToken();
        var place = admin.publishedDestination();
        MvcTestResult sent = browser.post(SUBMISSIONS, author, correction(place.slug(), "This place has closed."));
        assertThat(sent).bodyJson().extractingPath("$.placeId").as("only for administrators").isNull();
        int id = id(sent);
        assertThat(admin.post("/places/" + place.id() + "/archive", null)).hasStatusOk();

        MvcTestResult found = admin.get("/submissions/" + id);
        assertThat(found).hasStatusOk().bodyJson().extractingPath("$.placeId").isEqualTo(place.id());
        assertThat(found).bodyJson().extractingPath("$.place").as("no public page any more").isNull();
        assertThat(admin.get("/submissions/999999")).hasStatus(404);
    }

    private static String correction(String placeSlug, String message) {
        return """
                {"type": "PLACE_CORRECTION", "placeSlug": "%s", "message": "%s",
                 "evidenceUrl": "https://example.test/proof"}""".formatted(placeSlug, message);
    }

    private static String newListing(String type, String name, long categoryId) {
        return """
                {"type": "%s", "name": "%s", "categoryId": %d, "area": "Peelamedu",
                 "message": "Please add this, it opened last month.", "evidenceUrl": "https://example.test/new"}"""
                .formatted(type, name, categoryId);
    }

    private static int id(MvcTestResult result) {
        assertThat(result).hasStatus(201);
        return JsonPath.read(TestBrowser.body(result), "$.id");
    }

    private static void expectProblemWith(String field, MvcTestResult result) {
        assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly(field);
    }
}
