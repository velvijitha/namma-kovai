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
    void listsAllCategories() {
        assertThat(mvc.get().uri("/api/v1/categories")).hasStatusOk()
                .bodyJson().extractingPath("$.length()").isEqualTo(15);
    }

    @Test
    void filtersByKindInDisplayOrder() {
        assertThat(mvc.get().uri("/api/v1/categories?kind=EVENT")).hasStatusOk()
                .bodyJson().extractingPath("$[*].slug").asArray()
                .containsExactly("college-event", "technical-symposium", "hackathon",
                        "workshop", "competition", "cultural-event");
    }

    @Test
    void rejectsAnUnknownKindWithAProblemDetail() {
        assertThat(mvc.get().uri("/api/v1/categories?kind=HOTEL")).hasStatus(400)
                .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().hasPath("$.requestId");
    }
}
