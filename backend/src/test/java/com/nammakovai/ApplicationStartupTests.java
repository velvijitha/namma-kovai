package com.nammakovai;

import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestBrowser;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** Smoke test: does the application start, migrate the database and report healthy? */
@IntegrationTest
class ApplicationStartupTests {

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestBrowser browser;

    @Autowired
    private Flyway flyway;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StringRedisTemplate redis;

    @Test
    void flywayAppliesEveryMigration() {
        assertThat(flyway.info().pending()).isEmpty();
        assertThat(flyway.info().current().getVersion().getVersion()).isEqualTo("7");

        Integer tables = jdbc.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'
                """, Integer.class);
        assertThat(tables).isEqualTo(22); // V3 adds areas and listings, V6 the map check runs
    }

    @Test
    void redisStoresAndReturnsAValue() {
        redis.opsForValue().set("smoke-test", "hello");

        assertThat(redis.opsForValue().get("smoke-test")).isEqualTo("hello");
    }

    @Test
    void healthIsUpAndHidesInternalDetails() {
        assertThat(mvc.get().uri("/actuator/health")).hasStatusOk()
                .bodyJson().extractingPath("$.status").isEqualTo("UP");
        assertThat(mvc.get().uri("/actuator/health")).bodyJson().doesNotHavePath("$.components");
        assertThat(mvc.get().uri("/actuator/health/readiness")).hasStatusOk();
    }

    @Test
    void sensitiveActuatorEndpointsAreNotExposed() {
        // Even an administrator finds nothing there.
        String token = browser.loginAs("admin@test.example", "test-admin-password").accessToken();

        assertThat(browser.get("/actuator/env", token)).hasStatus(404);
        assertThat(browser.get("/actuator/beans", token)).hasStatus(404);
    }

    @Test
    void apiDocumentationListsOurEndpoints() {
        assertThat(mvc.get().uri("/v3/api-docs")).hasStatusOk()
                .bodyJson().hasPath("$.paths['/api/v1/categories']");
        // The user ID comes from the token, so it must not appear as an input field.
        assertThat(mvc.get().uri("/v3/api-docs")).bodyJson()
                .doesNotHavePath("$.paths['/api/v1/users/me'].get.parameters");
        // One input per field, otherwise the upload form in Swagger cannot work.
        assertThat(mvc.get().uri("/v3/api-docs")).bodyJson()
                .extractingPath("$.paths['/api/v1/admin/places/{placeId}/images'].post.parameters[*].name")
                .asArray().contains("altText", "credit", "license");
    }
}
