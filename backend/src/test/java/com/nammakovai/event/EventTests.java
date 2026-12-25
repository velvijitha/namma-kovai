package com.nammakovai.event;

import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestBrowser;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Events: what the admin may enter, and what visitors see at each status. */
@IntegrationTest
class EventTests {

    private static final LocalDate TODAY = CoimbatoreTime.today();

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestAdmin admin;

    @Autowired
    private TestBrowser browser;

    private record CreatedEvent(int id, String slug, int version) {
    }

    @Test
    void aLeadWithOnlyDatesIsSavedWithoutGuesses() {
        CreatedEvent event = create(newName("Hackathon"), TODAY.plusDays(10), TODAY.plusDays(11), "");
        assertThat(admin.post("/events/" + event.id() + "/publish", null)).hasStatusOk();

        MvcTestResult page = mvc.get().uri("/api/v1/events/" + event.slug()).exchange();
        assertThat(page).hasStatusOk();
        assertThat(page).bodyJson().extractingPath("$.startTime").isNull();
        assertThat(page).bodyJson().extractingPath("$.organizerName").isNull();
        assertThat(page).bodyJson().extractingPath("$.mode").isNull();
        assertThat(page).bodyJson().extractingPath("$.verification").isEqualTo("NEEDS_VERIFICATION");
        assertThat(page).bodyJson().extractingPath("$.category.slug").isEqualTo("hackathon");
    }

    @Test
    void visitorsSeeEventsOnlyWhileTheyArePublic() {
        CreatedEvent event = create(newName("Workshop"), TODAY.plusDays(5), TODAY.plusDays(5), "");
        String page = "/api/v1/events/" + event.slug();

        assertThat(mvc.get().uri(page)).as("draft").hasStatus(404);
        assertThat(upcoming("")).doesNotContain(event.slug());

        assertThat(admin.post("/events/" + event.id() + "/publish", null)).hasStatusOk();
        assertThat(upcoming("")).contains(event.slug());

        assertThat(admin.post("/events/" + event.id() + "/postpone", null)).hasStatusOk();
        assertThat(mvc.get().uri(page)).hasStatusOk().bodyJson().extractingPath("$.status").isEqualTo("POSTPONED");

        assertThat(admin.post("/events/" + event.id() + "/cancel", null)).hasStatusOk();
        assertThat(mvc.get().uri(page)).as("cancelled events stay visible with a label").hasStatusOk()
                .bodyJson().extractingPath("$.status").isEqualTo("CANCELLED");
        assertThat(admin.post("/events/" + event.id() + "/publish", null)).as("cancelled is final").hasStatus(409);

        assertThat(admin.post("/events/" + event.id() + "/archive", null)).hasStatusOk();
        assertThat(mvc.get().uri(page)).as("archived").hasStatus(404);
        // Create, publish, postpone, cancel and archive: five entries in the audit log.
        assertThat(admin.auditRows("EVENT", event.id())).isEqualTo(5);
    }

    @Test
    void endedEventsMoveToPastEvents() {
        CreatedEvent ended = create(newName("Ended"), TODAY.minusDays(3), TODAY.minusDays(1), "");
        CreatedEvent today = create(newName("Today"), TODAY.minusDays(1), TODAY, "");
        admin.post("/events/" + ended.id() + "/publish", null);
        admin.post("/events/" + today.id() + "/publish", null);

        assertThat(upcoming("")).contains(today.slug()).doesNotContain(ended.slug());
        assertThat(slugs("when=PAST")).contains(ended.slug()).doesNotContain(today.slug());
    }

    @Test
    void filtersByCategoryAreaAndWords() {
        String title = newName("Filter meetup");
        CreatedEvent event = create(title, TODAY.plusDays(2), TODAY.plusDays(2),
                ", \"areaId\": " + admin.areaId("rs-puram"));
        admin.post("/events/" + event.id() + "/publish", null);
        String word = title.substring(title.length() - 8);

        assertThat(upcoming("&category=hackathon")).contains(event.slug());
        assertThat(upcoming("&category=concert")).doesNotContain(event.slug());
        assertThat(upcoming("&area=rs-puram")).contains(event.slug());
        assertThat(upcoming("&area=gandhipuram")).doesNotContain(event.slug());
        assertThat(upcoming("&q=" + word)).containsExactly(event.slug());
        // Each word may be in a different field: the title, the kind of event and the area.
        assertThat(upcoming("&q=hackathon rs puram " + word)).containsExactly(event.slug());
        assertThat(upcoming("&q=hackathon gandhipuram " + word)).isEmpty();
    }

    @Test
    void refusesDetailsThatDoNotFitTogether() {
        String name = newName("Wrong");
        expectProblemWith("endDate", admin.post("/events", json(name, TODAY.plusDays(2), TODAY.plusDays(1), "")));
        expectProblemWith("startTime", admin.post("/events",
                json(name, TODAY, TODAY, ", \"endTime\": \"17:00\"")));
        expectProblemWith("endTime", admin.post("/events",
                json(name, TODAY, TODAY, ", \"startTime\": \"18:00\", \"endTime\": \"09:00\"")));
        expectProblemWith("registrationDeadline", admin.post("/events",
                json(name, TODAY, TODAY, ", \"registrationDeadline\": \"" + TODAY.plusDays(1) + "\"")));
        expectProblemWith("checkedOn", admin.post("/events",
                json(name, TODAY, TODAY, ", \"verification\": \"PLATFORM_CONFIRMED\"")));
        expectProblemWith("checkedOn", admin.post("/events",
                json(name, TODAY, TODAY, ", \"checkedOn\": \"" + TODAY + "\"")));
        expectProblemWith("checkedOn", admin.post("/events", json(name, TODAY, TODAY,
                ", \"verification\": \"VERIFIED\", \"checkedOn\": \"" + TODAY.plusDays(1) + "\"")));
        expectProblemWith("categoryId", admin.post("/events", json(name, TODAY, TODAY, "")
                .replace("\"categoryId\": " + admin.categoryId("EVENT", "hackathon"),
                        "\"categoryId\": " + admin.categoryId("DESTINATION", "temples"))));
        expectProblemWith("registrationUrl", admin.post("/events",
                json(name, TODAY, TODAY, ", \"registrationUrl\": \"javascript:alert(1)\"")));
        expectProblemWith("sourceUrl", admin.post("/events",
                json(name, TODAY, TODAY, "").replace("\"sourceUrl\": \"https://example.test/source\"",
                        "\"sourceUrl\": null")));
    }

    @Test
    void theSameTitleGetsItsOwnWebAddress() {
        String title = newName("Twin");
        CreatedEvent first = create(title, TODAY.plusDays(1), TODAY.plusDays(1), "");
        CreatedEvent second = create(title, TODAY.plusDays(8), TODAY.plusDays(8), "");

        assertThat(second.slug()).isEqualTo(first.slug() + "-2");
    }

    @Test
    void anEventIsChangedOnlyByWhoeverSawTheLatestVersion() {
        String title = newName("Meetup");
        CreatedEvent event = create(title, TODAY.plusDays(3), TODAY.plusDays(3), "");
        CreatedEvent other = create(newName("Other"), TODAY.plusDays(3), TODAY.plusDays(3), "");
        String path = "/events/" + event.id();
        String version = ", \"version\": " + event.version();

        expectProblemWith("version", admin.put(path, json(title, TODAY, TODAY, "")));
        expectProblemWith("slug", admin.put(path, json(title, TODAY, TODAY, version + ", \"slug\": \"" + other.slug() + "\"")));

        MvcTestResult saved = admin.put(path, json("New name", TODAY.plusDays(4), TODAY.plusDays(4), version));
        assertThat(saved).hasStatusOk();
        assertThat(saved).bodyJson().extractingPath("$.event.title").isEqualTo("New name");
        assertThat(saved).bodyJson().extractingPath("$.event.slug").as("shared links keep working").isEqualTo(event.slug());

        // A second administrator still has the old page open.
        assertThat(admin.put(path, json("Old page", TODAY, TODAY, version))).hasStatus(409);
        assertThat(admin.get(path)).hasStatusOk().bodyJson().extractingPath("$.event.title").isEqualTo("New name");
        assertThat(admin.auditRows("EVENT", event.id())).as("create and one update").isEqualTo(2);
    }

    @Test
    void anArchivedEventComesBackAsADraft() {
        CreatedEvent event = create(newName("Comeback"), TODAY.plusDays(3), TODAY.plusDays(3), "");
        assertThat(admin.post("/events/" + event.id() + "/restore", null)).as("not archived yet").hasStatus(409);
        assertThat(admin.post("/events/" + event.id() + "/archive", null)).hasStatusOk();
        assertThat(admin.get("/events?status=ARCHIVED&size=50")).hasStatusOk()
                .bodyJson().extractingPath("$.items[*].id").asArray().contains(event.id());
        assertThat(admin.post("/events/" + event.id() + "/restore", null)).hasStatusOk()
                .bodyJson().extractingPath("$.status").isEqualTo("DRAFT");
        assertThat(mvc.get().uri("/api/v1/events/" + event.slug())).as("still hidden").hasStatus(404);
    }

    @Test
    void visitorsCorrectAPublicEvent() {
        CreatedEvent event = create(newName("Fest"), TODAY.plusDays(3), TODAY.plusDays(3), "");
        String token = browser.registerNewUser().accessToken();
        String correction = """
                {"type": "EVENT_CORRECTION", "eventSlug": "%s", "message": "The fest was moved to Sunday.",
                 "evidenceUrl": "https://example.test/event"}""".formatted(event.slug());
        assertThat(browser.post("/api/v1/submissions", token, correction)).as("a draft").hasStatus(404);
        assertThat(admin.post("/events/" + event.id() + "/publish", null)).hasStatusOk();
        assertThat(browser.post("/api/v1/submissions", token, correction)).hasStatus(201)
                .bodyJson().extractingPath("$.eventSlug").isEqualTo(event.slug());
    }

    @Test
    void aTamilTitleNeedsAWebAddress() {
        expectProblemWith("slug", admin.post("/events", json("பொங்கல் விழா", TODAY, TODAY, "")));
        assertThat(admin.post("/events", json("பொங்கல் விழா", TODAY, TODAY,
                ", \"slug\": \"" + newName("pongal").replace(' ', '-') + "\""))).hasStatus(201);
    }

    @Test
    void onlyAdministratorsManageEvents() {
        String json = json(newName("Not mine"), TODAY, TODAY, "");
        assertThat(browser.post("/api/v1/admin/events", null, json)).as("visitor").hasStatus(401);
        assertThat(browser.post("/api/v1/admin/events", browser.registerNewUser().accessToken(), json))
                .as("citizen").hasStatus(403);
    }

    private CreatedEvent create(String title, LocalDate start, LocalDate end, String extra) {
        MvcTestResult result = admin.post("/events", json(title, start, end, extra));
        assertThat(result).hasStatus(201);
        String body = TestBrowser.body(result);
        return new CreatedEvent(JsonPath.read(body, "$.id"), JsonPath.read(body, "$.event.slug"),
                JsonPath.read(body, "$.version"));
    }

    private String json(String title, LocalDate start, LocalDate end, String extra) {
        return """
                {"categoryId": %d, "title": "%s", "summary": "Only used by the tests",
                 "startDate": "%s", "endDate": "%s", "sourceUrl": "https://example.test/source"%s}"""
                .formatted(admin.categoryId("EVENT", "hackathon"), title, start, end, extra);
    }

    private List<String> upcoming(String filters) {
        return slugs("when=UPCOMING" + filters);
    }

    private List<String> slugs(String query) {
        List<String> slugs = new ArrayList<>();
        int pages;
        int page = 0;
        do {
            MvcTestResult result = mvc.get().uri("/api/v1/events?size=50&page=" + page + "&" + query).exchange();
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
