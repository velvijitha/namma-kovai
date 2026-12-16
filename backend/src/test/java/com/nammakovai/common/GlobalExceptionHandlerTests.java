package com.nammakovai.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.common.exception.ConflictException;
import com.nammakovai.common.exception.ResourceNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.sql.SQLException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Loads only the web layer (no database) and checks each error's status and JSON. */
@WebMvcTest(GlobalExceptionHandlerTests.FailingController.class)
@Import(GlobalExceptionHandlerTests.FailingController.class)
class GlobalExceptionHandlerTests {

    @Autowired
    private MockMvcTester mvc;

    @Test
    void notFoundBecomes404() {
        assertProblem(mvc.get().uri("/fail/not-found").exchange(), 404, "No such place.");
    }

    @Test
    void missingPermissionInsideAServiceBecomes403() {
        assertProblem(mvc.get().uri("/fail/denied").exchange(), 403, "You do not have permission to do this.");
    }

    @Test
    void conflictBecomes409() {
        assertProblem(mvc.get().uri("/fail/conflict").exchange(), 409, "Already done.");
    }

    @Test
    void simultaneousEditBecomes409() {
        assertProblem(mvc.get().uri("/fail/optimistic-lock").exchange(), 409,
                "Someone else changed this item while you were editing it. Reload it and try again.");
    }

    @Test
    void knownUniqueConstraintGetsAFriendlyMessage() {
        assertProblem(mvc.get().uri("/fail/duplicate-email").exchange(), 409,
                "An account with this e-mail address already exists.");
    }

    @Test
    void checkConstraintBecomes400WithoutDatabaseDetails() {
        MvcTestResult result = mvc.get().uri("/fail/check-constraint").exchange();

        assertProblem(result, 400, "The submitted data is not valid.");
        assertThat(result).bodyText().doesNotContain("ck_places_status");
    }

    @Test
    void unexpectedErrorBecomes500WithoutInternalDetails() {
        MvcTestResult result = mvc.get().uri("/fail/unexpected").exchange();

        assertProblem(result, 500, "Something went wrong on our side. Please try again later.");
        assertThat(result).bodyText().doesNotContain("secret internal detail");
    }

    @Test
    void invalidBodyListsEveryWrongField() {
        MvcTestResult result = mvc.post().uri("/fail/body").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \" \", \"rating\": 9}").exchange();

        assertProblem(result, 400, "One or more fields are not valid.");
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactlyInAnyOrder("name", "rating");
    }

    @Test
    void invalidQueryParameterNamesTheParameter() {
        MvcTestResult result = mvc.get().uri("/fail/param?size=0").exchange();

        assertProblem(result, 400, "One or more fields are not valid.");
        assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("size");
    }

    @Test
    void brokenJsonBecomes400() {
        assertThat(mvc.post().uri("/fail/body").contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .hasStatus(400).bodyJson().hasPath("$.requestId");
    }

    @Test
    void unknownAddressBecomes404() {
        assertProblem(mvc.get().uri("/no/such/page").exchange(), 404, "There is nothing at this address.");
    }

    @Test
    void safeRequestIdIsReusedInHeaderAndBody() {
        MvcTestResult result = mvc.get().uri("/fail/not-found").header("X-Request-Id", "my-request-123").exchange();

        assertThat(result).hasHeader("X-Request-Id", "my-request-123");
        assertThat(result).bodyJson().extractingPath("$.requestId").isEqualTo("my-request-123");
    }

    @Test
    void unsafeRequestIdIsReplaced() {
        MvcTestResult result = mvc.get().uri("/fail/not-found")
                .header("X-Request-Id", "bad id\nFAKE LOG LINE").exchange();

        assertThat(result.getResponse().getHeader("X-Request-Id")).matches("[0-9a-f-]{36}");
    }

    private static void assertProblem(MvcTestResult result, int status, String detail) {
        assertThat(result).hasStatus(status).hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo(detail);
        assertThat(result).bodyJson().extractingPath("$.requestId").asString().isNotBlank();
    }

    record Body(@NotBlank String name, @Min(1) @Max(5) int rating) {
    }

    /** This test is about error messages only. AccessRulesTests checks the real security rules. */
    @TestConfiguration
    static class OpenSecurity {

        @Bean
        SecurityFilterChain allowEverything(HttpSecurity http) throws Exception {
            return http.authorizeHttpRequests(rules -> rules.anyRequest().permitAll())
                    .csrf(csrf -> csrf.disable()).build();
        }
    }

    /** Exists only for this test: each address fails in one particular way. */
    @RestController
    static class FailingController {

        @GetMapping("/fail/{how}")
        void fail(@PathVariable String how) {
            switch (how) {
                case "not-found" -> throw new ResourceNotFoundException("No such place.");
                case "denied" -> throw new AccessDeniedException("@PreAuthorize said no");
                case "conflict" -> throw new ConflictException("Already done.");
                case "optimistic-lock" -> throw new OptimisticLockingFailureException("stale version");
                case "duplicate-email" -> throw violation("23505", "uq_users_email");
                case "check-constraint" -> throw violation("23514", "ck_places_status");
                default -> throw new IllegalStateException("secret internal detail");
            }
        }

        @GetMapping("/fail/param")
        void param(@RequestParam @Min(1) int size) {
        }

        @PostMapping("/fail/body")
        void body(@Valid @RequestBody Body body) {
        }

        private static DataIntegrityViolationException violation(String sqlState, String constraint) {
            SQLException cause = new SQLException("violates " + constraint, sqlState);
            return new DataIntegrityViolationException("could not execute statement",
                    new ConstraintViolationException("could not execute statement", cause, constraint));
        }
    }
}
