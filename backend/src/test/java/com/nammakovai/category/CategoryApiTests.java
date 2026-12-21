package com.nammakovai.category;

import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** The full path: HTTP request, controller, service, repository, PostgreSQL and back. */
@IntegrationTest
class CategoryApiTests {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void listsAllCategoriesWithTheirSectionAndCount() {
        var json = assertThat(mvc.get().uri("/api/v1/categories")).hasStatusOk().bodyJson();
        // 10 places to visit and shop, 14 kinds of food place, 85 directory types, 17 event types.
        json.extractingPath("$.length()").isEqualTo(131);
        json.extractingPath("$[0].section").isEqualTo("FOOD"); // the menu order of the website
        json.extractingPath("$[125].section").isEqualTo("EVENTS");
        json.hasPath("$[0].count");
    }

    @Test
    void filtersByKindInDisplayOrder() {
        assertThat(mvc.get().uri("/api/v1/categories?kind=EVENT")).hasStatusOk()
                .bodyJson().extractingPath("$[*].slug").asArray()
                .hasSize(17)
                .startsWith("college-event", "technical-symposium", "hackathon",
                        "workshop", "competition", "cultural-event", "meetup");
    }

    @Test
    void filtersBySection() {
        assertThat(mvc.get().uri("/api/v1/categories?section=SHOPPING")).hasStatusOk()
                .bodyJson().extractingPath("$[*].slug").asArray()
                .containsExactly("malls", "markets", "textiles", "jewellery", "electronics",
                        "books-sports", "home-furniture");
        assertThat(mvc.get().uri("/api/v1/categories?section=STAYS")).hasStatusOk()
                .bodyJson().extractingPath("$[*].kind").asArray()
                .hasSize(8).containsOnly("LISTING");
    }

    @Test
    void rejectsAnUnknownKindWithAProblemDetail() {
        assertThat(mvc.get().uri("/api/v1/categories?kind=HOTEL")).hasStatus(400)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().hasPath("$.requestId");
    }

    @Test
    void rejectsAnUnknownSection() {
        assertThat(mvc.get().uri("/api/v1/categories?section=NIGHTLIFE")).hasStatus(400);
    }
}
