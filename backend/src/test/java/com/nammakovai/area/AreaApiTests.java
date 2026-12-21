package com.nammakovai.area;

import static com.nammakovai.support.TestAdmin.newName;
import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** The 24 neighbourhood pages. Anyone may read them, without logging in. */
@IntegrationTest
class AreaApiTests {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestAdmin admin;

    @Test
    void listsTheAreasOfTheResearchDocumentInOrder() {
        var json = assertThat(mvc.get().uri("/api/v1/areas")).hasStatusOk().bodyJson();
        json.extractingPath("$.length()").isEqualTo(24);
        json.extractingPath("$[0].slug").isEqualTo("gandhipuram");
        json.extractingPath("$[23].slug").isEqualTo("selvapuram");
        json.hasPath("$[0].placeCount");
        // The section split is only on the page of one area.
        json.extractingPath("$[0].placesBySection").isNull();
    }

    @Test
    void anAreaPageCountsItsPublicPlacesBySection() {
        long before = count("saravanampatti", "EDUCATION");
        admin.publishedListing(newName("College"), "engineering-colleges", "saravanampatti");

        MvcTestResult page = mvc.get().uri("/api/v1/areas/saravanampatti").exchange();
        assertThat(page).hasStatusOk();
        assertThat(page).bodyJson().extractingPath("$.name").isEqualTo("Saravanampatti");
        assertThat(page).bodyJson().extractingPath("$.description").asString().isNotBlank();
        assertThat(count("saravanampatti", "EDUCATION")).isEqualTo(before + 1);
    }

    @Test
    void anUnknownAreaIsAProblemDetail() {
        assertThat(mvc.get().uri("/api/v1/areas/atlantis")).hasStatus(404)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").isEqualTo("This area is not in our list.");
    }

    private long count(String area, String section) {
        String json = com.nammakovai.support.TestBrowser.body(mvc.get().uri("/api/v1/areas/" + area).exchange());
        java.util.Map<String, Number> bySection = com.jayway.jsonpath.JsonPath.read(json, "$.placesBySection");
        Number value = bySection.get(section);
        return value == null ? 0 : value.longValue();
    }
}
