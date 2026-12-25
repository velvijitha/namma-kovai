package com.nammakovai.auth;

import static com.nammakovai.support.TestBrowser.PASSWORD;
import static com.nammakovai.support.TestBrowser.body;
import static com.nammakovai.support.TestBrowser.newEmail;
import static com.nammakovai.support.TestBrowser.toLogin;
import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestBrowser.Login;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class RegisterAndLoginTests {

    @Autowired
    private TestBrowser browser;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void registeringCreatesACitizenAndLogsIn() {
        MvcTestResult result = browser.register("  New.User@Test.Example ", PASSWORD, "  Asha  ");

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.user.email").isEqualTo("new.user@test.example");
        assertThat(result).bodyJson().extractingPath("$.user.displayName").isEqualTo("Asha");
        assertThat(result).bodyJson().extractingPath("$.user.roles").asArray().containsExactly("CITIZEN");
        assertThat(result).bodyJson().extractingPath("$.expiresInSeconds").isEqualTo(900);
        assertThat(browser.get("/api/v1/users/me", toLogin(result).accessToken())).hasStatusOk();
    }

    @Test
    void refreshTokenIsOnlyInAProtectedCookie() {
        MvcTestResult result = browser.register(newEmail(), PASSWORD, "Asha");

        assertThat(result.getResponse().getHeader("Set-Cookie"))
                .contains("HttpOnly", "Secure", "SameSite=Strict", "Path=/api/v1/auth", "Max-Age=604800");
        assertThat(body(result)).doesNotContain(toLogin(result).refreshToken());
    }

    @Test
    void databaseHoldsOnlyHashes() {
        Login login = browser.registerNewUser();

        String passwordHash = jdbc.queryForObject(
                "SELECT password_hash FROM users WHERE id = ?", String.class, login.userId());
        String tokenHash = jdbc.queryForObject(
                "SELECT token_hash FROM refresh_tokens WHERE user_id = ?", String.class, login.userId());
        assertThat(passwordHash).startsWith("$2a$12$").doesNotContain(PASSWORD);
        assertThat(tokenHash).hasSize(64).isNotEqualTo(login.refreshToken());
    }

    @Test
    void nobodyCanRegisterAsAdministrator() {
        MvcTestResult result = browser.postJson("/api/v1/auth/register", """
                {"email": "%s", "password": "%s", "displayName": "Sneaky",
                 "roles": ["ADMIN"], "role": "ADMIN", "status": "ACTIVE", "id": 1}""".formatted(newEmail(), PASSWORD));

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.user.roles").asArray().containsExactly("CITIZEN");
        assertThat(browser.get("/api/v1/admin/anything", toLogin(result).accessToken())).hasStatus(403);
    }

    @Test
    void sameEmailInOtherLettersIsADuplicate(CapturedOutput log) {
        Login existing = browser.registerNewUser();

        MvcTestResult result = browser.register(existing.email().toUpperCase(), PASSWORD, "Copy");

        assertThat(result).hasStatus(409);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .isEqualTo("An account with this e-mail address already exists.");
        assertThat(log).contains("uq_users_email").doesNotContain(existing.email());
    }

    @Test
    void sameEmailAtTheSameMomentCreatesOneAccount() throws Exception {
        String email = newEmail();
        Callable<Integer> signUp = () -> browser.register(email, PASSWORD, "Racer").getResponse().getStatus();

        List<Integer> statuses;
        try (ExecutorService threads = Executors.newFixedThreadPool(5)) {
            statuses = threads.invokeAll(List.of(signUp, signUp, signUp, signUp, signUp)).stream()
                    .map(RegisterAndLoginTests::valueOf).toList();
        }

        assertThat(statuses).containsExactlyInAnyOrder(201, 409, 409, 409, 409);
    }

    @ParameterizedTest(name = "{0} / {1} / {2} -> {3}")
    @CsvSource({
            "not-an-email,       long enough password, Asha,    email",
            "asha@home,          long enough password, Asha,    email",
            "asha@test.example,  short,                Asha,    password",
            "asha@test.example,  long enough password, A,       displayName",
            "asha@test.example,  long enough password, As\\nha, displayName",
            "a\\u0000@test.example, long enough password, Asha, email",
    })
    void invalidSignUpNamesTheWrongField(String email, String password, String displayName, String field) {
        MvcTestResult result = browser.register(email, password, displayName);

        assertThat(result).hasStatus(400);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray().containsExactly(field);
    }

    @Test
    void passwordLimitIsCountedInBytes() {
        // 24 Tamil letters are 72 bytes: the most BCrypt can use. One more is too long.
        String letters = "கசடதபறயரலவ".repeat(3);
        assertThat(browser.register(newEmail(), letters.substring(0, 24), "Asha")).hasStatus(201);
        MvcTestResult tooLong = browser.register(newEmail(), letters.substring(0, 25), "Asha");
        assertThat(tooLong).hasStatus(400);
        assertThat(tooLong).bodyJson().extractingPath("$.errors[0].message").asString().contains("long");
    }

    @Test
    void emptyBodyIsABadRequest() {
        MvcTestResult result = browser.postJson("/api/v1/auth/register", "{}");

        assertThat(result).hasStatus(400);
        assertThat(result).bodyJson().extractingPath("$.errors[*].field").asArray()
                .containsExactlyInAnyOrder("email", "password", "displayName");
    }

    @Test
    void loginWorksAndIsRemembered() {
        Login account = browser.registerNewUser();
        jdbc.update("UPDATE users SET last_login_at = NULL WHERE id = ?", account.userId());

        assertThat(browser.login(account.email().toUpperCase(), PASSWORD)).hasStatusOk();

        assertThat(jdbc.queryForObject("SELECT last_login_at IS NOT NULL FROM users WHERE id = ?",
                Boolean.class, account.userId())).isTrue();
    }

    @Test
    void wrongPasswordUnknownEmailAndDisabledAccountLookTheSame() {
        Login disabled = browser.registerNewUser();
        jdbc.update("UPDATE users SET status = 'DISABLED' WHERE id = ?", disabled.userId());

        for (MvcTestResult result : List.of(
                browser.login(browser.registerNewUser().email(), "wrong password"),
                browser.login(newEmail(), PASSWORD),
                browser.login(disabled.email(), PASSWORD),
                browser.login(newEmail(), "x".repeat(150)))) {
            assertThat(result).hasStatus(401);
            assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Invalid e-mail or password.");
            assertThat(result.getResponse().getHeader("Set-Cookie")).isNull();
        }
    }

    private static int valueOf(Future<Integer> future) {
        try {
            return future.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
