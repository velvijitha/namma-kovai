package com.nammakovai.place;

import static com.nammakovai.support.TestAdmin.created;
import static com.nammakovai.support.TestAdmin.detailsJson;
import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestAdmin.CreatedPlace;
import com.nammakovai.support.TestBrowser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Adding and editing places. */
@IntegrationTest
class AdminPlaceTests {

    @Autowired
    private TestAdmin admin;

    @Test
    void createsADraftAndSaysWhereItIs() {
        MvcTestResult result = admin.post("/destinations", admin.destinationJson(newName("New"), "temples", null));
        CreatedPlace place = created(result);

        assertThat(result).hasHeader("Location", "/api/v1/admin/places/" + place.id());
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("DRAFT");
        assertThat(admin.get("/places/" + place.id())).hasStatusOk();
        assertThat(admin.get("/places?status=DRAFT&size=50")).hasStatusOk()
                .bodyJson().extractingPath("$.items[*].id").asArray().contains(place.id());
    }

    @Test
    void findsPlacesByNameAreaStatusAndSection() {
        String name = newName("Findable 100%");
        CreatedPlace college = admin.publishedListing(name, "engineering-colleges", null);
        CreatedPlace draft = admin.draftDestination(name);
        String search = "/places?q=" + name.toUpperCase();

        assertThat(admin.get(search)).hasStatusOk().bodyJson().extractingPath("$.items[*].id").asArray()
                .as("newest first").containsExactly(draft.id(), college.id());
        assertThat(admin.get(search + "&status=DRAFT")).bodyJson().extractingPath("$.items[*].id").asArray()
                .containsExactly(draft.id());
        assertThat(admin.get(search + "&section=EDUCATION")).bodyJson().extractingPath("$.items[*].id").asArray()
                .containsExactly(college.id());
        assertThat(admin.get(search + "&verification=VERIFIED")).bodyJson().extractingPath("$.totalItems").isEqualTo(0);
        assertThat(admin.get("/places?section=EDUCATION&q=" + college.slug())).bodyJson().extractingPath("$.items[0].area")
                .isEqualTo("Test area");
        assertThat(admin.get("/places?q=" + "x".repeat(61))).hasStatus(400);
        assertThat(admin.get("/places?section=NOWHERE")).hasStatus(400);
    }

    @Test
    void reportsEveryWrongFieldAtOnce() {
        MvcTestResult result = admin.post("/destinations", """
                {"details": {"name": " ", "shortDescription": "short", "latitude": 48.1, "longitude": 11.5,
                             "websiteUrl": "javascript:alert(1)", "phone": "call me"}}""");

        assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactlyInAnyOrder("hiddenGem", "details.categoryId", "details.name",
                        "details.shortDescription", "details.latitude", "details.longitude",
                        "details.websiteUrl", "details.phone");
    }

    @Test
    void refusesValuesThatDoNotFitTogether() {
        String name = newName("Wrong");
        // A cafe is not a destination.
        expectProblemWith("details.categoryId", admin.post("/destinations", """
                {"details": %s, "hiddenGem": false}""".formatted(
                detailsJson(name, admin.categoryId("RESTAURANT", "cafe")))));
        expectProblemWith("cuisineIds", admin.post("/restaurants", """
                {"details": %s, "cuisineIds": [999999]}""".formatted(
                detailsJson(name, admin.categoryId("RESTAURANT", "cafe")))));

        String destination = admin.destinationJson(name, "temples", null);
        expectProblemWith("details.verifiedOn", admin.post("/destinations", destination.replace(
                "\"source\"", "\"verifiedOn\": \"" + CoimbatoreTime.today().plusDays(1) + "\", \"source\"")));
        expectProblemWith("details.source", admin.post("/destinations", destination.replace(
                "\"source\": \"Test data\"", "\"verifiedOn\": \"2026-01-01\"")));
    }

    @Test
    void needsASourceBeforePublishing() {
        CreatedPlace place = created(admin.post("/destinations",
                admin.destinationJson(newName("No source"), "temples", null).replace("Test data", "")));

        expectProblemWith("details.source", admin.post("/places/" + place.id() + "/publish", null));
    }

    @Test
    void statusChangesFollowTheRules() {
        String path = "/places/" + admin.publishedDestination().id();

        assertThat(admin.post(path + "/publish", null)).as("already public").hasStatus(409);
        assertThat(admin.post(path + "/restore", null)).as("not archived").hasStatus(409);
        assertThat(admin.post(path + "/archive", null)).hasStatusOk();
        assertThat(admin.post(path + "/publish", null)).as("must be restored first").hasStatus(409);
        assertThat(admin.post("/places/999999/publish", null)).hasStatus(404);
    }

    @Test
    void makesReadableWebAddresses() {
        String name = newName("Café & Çatering");
        String expected = "cafe-catering-" + name.substring(name.length() - 8);

        assertThat(admin.draftDestination(name).slug()).isEqualTo(expected);
        assertThat(admin.draftDestination(name).slug()).as("same name again").isEqualTo(expected + "-2");

        // Our rule cannot spell Tamil letters, so the admin must choose the address.
        String tamil = admin.destinationJson("கோவை", "temples", null);
        expectProblemWith("slug", admin.post("/destinations", tamil));
        String withSlug = tamil.replaceFirst("\\{", "{\"slug\": \"" + expected + "-tamil\", ");
        assertThat(created(admin.post("/destinations", withSlug)).slug()).isEqualTo(expected + "-tamil");
        assertThat(admin.post("/destinations", withSlug)).as("address is taken").hasStatus(409)
                .bodyJson().extractingPath("$.detail").asString().contains("web address");
    }

    @Test
    void editingKeepsTheWebAddressSoOldLinksWork() {
        CreatedPlace place = admin.draftDestination(newName("Old name"));
        String newName = newName("New name");

        MvcTestResult result = admin.put("/destinations/" + place.id(),
                admin.destinationJson(newName, "parks-nature", place.version()));

        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.details.name").isEqualTo(newName);
        assertThat(result).bodyJson().extractingPath("$.slug").isEqualTo(place.slug());
        assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(place.version() + 1);
    }

    @Test
    void aRestaurantIsEditedWithItsCuisinesAndPrice() {
        CreatedPlace cafe = admin.publishedRestaurant();
        int version = JsonPath.read(TestBrowser.body(admin.get("/places/" + cafe.id())), "$.version");
        String path = "/restaurants/" + cafe.id();
        String name = newName("Renamed cafe");

        MvcTestResult saved = admin.put(path, admin.restaurantJson(name, "cafe", version).replace("PURE_VEG", "VEG_AND_NON_VEG"));
        assertThat(saved).hasStatusOk();
        assertThat(saved).bodyJson().extractingPath("$.details.name").isEqualTo(name);
        assertThat(saved).bodyJson().extractingPath("$.restaurant.vegType").isEqualTo("VEG_AND_NON_VEG");
        assertThat(saved).bodyJson().extractingPath("$.restaurant.cuisines.length()").isEqualTo(2);
        assertThat(admin.put(path, admin.restaurantJson(name, "cafe", version))).as("an old page").hasStatus(409);
        expectProblemWith("details.source", admin.put(path, admin.restaurantJson(name, "cafe", version + 1)
                .replace("\"Test data\"", "null")));
    }

    @Test
    void aRestaurantIsNotADestination() {
        CreatedPlace cafe = admin.publishedRestaurant();

        assertThat(admin.put("/destinations/" + cafe.id(), admin.destinationJson("Name", "temples", 0)))
                .hasStatus(404);
    }

    /** Two admins open the same form. The second one to save must not erase the work of the first. */
    @Test
    void refusesToSaveOverANewerVersion() {
        CreatedPlace place = admin.draftDestination(newName("Shared"));
        String path = "/destinations/" + place.id();
        String first = newName("First");

        assertThat(admin.put(path, admin.destinationJson(first, "temples", place.version()))).hasStatusOk();
        int auditRows = admin.auditRows("PLACE", place.id());

        assertThat(admin.put(path, admin.destinationJson("Second", "temples", place.version()))).hasStatus(409);
        expectProblemWith("version", admin.put(path, admin.destinationJson("Third", "temples", null)));
        assertThat(admin.get("/places/" + place.id())).bodyJson().extractingPath("$.details.name").isEqualTo(first);
        assertThat(admin.auditRows("PLACE", place.id())).as("nothing changed, nothing logged").isEqualTo(auditRows);
    }

    @Test
    void openingHoursCanBeSetReplacedAndRemoved() {
        CreatedPlace place = admin.publishedDestination();
        String path = "/places/" + place.id() + "/opening-hours";

        MvcTestResult result = admin.put(path, """
                {"verifiedOn": "2026-01-15", "source": "Board at the entrance", "slots": [
                  {"day": "MONDAY", "opensAt": "16:00", "closesAt": "20:00"},
                  {"day": "MONDAY", "opensAt": "06:00", "closesAt": "12:30"},
                  {"day": "SUNDAY", "opensAt": "18:00", "closesAt": "02:00"}]}""");
        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.openingHours.verifiedOn").isEqualTo("2026-01-15");
        assertThat(result).bodyJson().extractingPath("$.openingHours.slots[*].opensAt").asArray()
                .containsExactly("06:00", "16:00", "18:00");
        // The same data again must not trip over its own old rows.
        assertThat(admin.put(path, """
                {"verifiedOn": "2026-02-01", "source": "Phone call", "slots": [
                  {"day": "MONDAY", "opensAt": "06:00", "closesAt": "13:00"}]}""")).hasStatusOk()
                .bodyJson().extractingPath("$.openingHours.slots.length()").isEqualTo(1);
        assertThat(admin.delete(path)).hasStatusOk().bodyJson().extractingPath("$.openingHours").isNull();
        assertThat(admin.auditRows("PLACE", place.id())).as("create, publish and three times hours").isEqualTo(5);
    }

    @Test
    void openingHoursMustMakeSense() {
        String path = "/places/" + admin.draftDestination(newName("Hours")).id() + "/opening-hours";

        expectProblemWith("slots", admin.put(path, """
                {"verifiedOn": "2026-01-15", "source": "Board", "slots": [
                  {"day": "FRIDAY", "opensAt": "09:00", "closesAt": "13:00"},
                  {"day": "FRIDAY", "opensAt": "12:00", "closesAt": "18:00"}]}"""));
        expectProblemWith("source", admin.put(path, """
                {"verifiedOn": "2026-01-15", "slots": [
                  {"day": "FRIDAY", "opensAt": "09:00", "closesAt": "13:00"}]}"""));
        assertThat(admin.put(path, """
                {"verifiedOn": "2026-01-15", "source": "Board", "slots": [
                  {"day": "FUNDAY", "opensAt": "25:00", "closesAt": "13:00"}]}""")).hasStatus(400);
    }

    private static void expectProblemWith(String field, MvcTestResult result) {
        assertThat(result).hasStatus(400).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactly(field);
    }
}
