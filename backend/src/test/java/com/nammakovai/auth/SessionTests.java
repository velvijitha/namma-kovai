package com.nammakovai.auth;

import static com.nammakovai.support.TestBrowser.PASSWORD;
import static com.nammakovai.support.TestBrowser.toLogin;
import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestBrowser.Login;
import jakarta.persistence.EntityManager;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.locks.LockSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

/** Refresh, logout, password change, and what happens when a refresh token is stolen. */
@IntegrationTest
class SessionTests {

    private static final String NEW_PASSWORD = "another good password";

    @Autowired
    private TestBrowser browser;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private SessionService sessions;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private EntityManager entityManager;

    @Test
    void refreshGivesNewTokens() {
        Login first = browser.registerNewUser();

        MvcTestResult result = browser.refresh(first.refreshToken());

        assertThat(result).hasStatusOk();
        Login second = toLogin(result);
        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(browser.get("/api/v1/users/me", second.accessToken())).hasStatusOk();
        Login third = toLogin(browser.refresh(second.refreshToken()));
        assertThat(third.refreshToken()).isNotIn(first.refreshToken(), second.refreshToken());
    }

    @Test
    void aRefreshWhoseAnswerWasLostCanBeRepeated() {
        Login login = browser.registerNewUser();
        // The page reloads while this refresh is on its way: the server answers, the browser never sees it.
        Login lost = toLogin(browser.refresh(login.refreshToken()));

        MvcTestResult again = browser.refresh(login.refreshToken());

        assertThat(again).hasStatusOk();
        Login now = toLogin(again);
        assertThat(now.refreshToken()).isEqualTo(lost.refreshToken());
        assertThat(browser.get("/api/v1/users/me", now.accessToken())).hasStatusOk();
        assertThat(browser.refresh(now.refreshToken())).hasStatusOk();
        assertThat(sessionRows(login)).isEqualTo(3); // no extra tokens were made for the repeat
    }

    @Test
    void oldTokenSentLaterIsTheftAndEndsOnlyThatLogin() {
        Login laptop = browser.registerNewUser();
        Login phone = browser.loginAs(laptop.email(), PASSWORD);
        Login laptopNow = toLogin(browser.refresh(laptop.refreshToken()));
        pretendTokensWereUsedAMinuteAgo(laptop);

        assertThat(browser.refresh(laptop.refreshToken())).hasStatus(401);

        // The thief and the laptop shared that login, so it ends for both. The phone never had the token.
        assertThat(browser.refresh(laptopNow.refreshToken())).hasStatus(401);
        assertThat(sessionRows(laptop)).isEqualTo(1);
        Login phoneNow = toLogin(browser.refresh(phone.refreshToken()));
        assertThat(browser.get("/api/v1/users/me", phoneNow.accessToken())).hasStatusOk();
        // The dead token stays dead, and a new login works normally.
        assertThat(browser.refresh(laptop.refreshToken())).hasStatus(401);
        Login again = browser.loginAs(laptop.email(), PASSWORD);
        assertThat(browser.refresh(again.refreshToken())).hasStatusOk();
    }

    @Test
    void manyTabsRefreshingAtOnceAllGetTheSameNewCookie() throws Exception {
        Login login = browser.registerNewUser();
        Callable<MvcTestResult> refresh = () -> browser.refresh(login.refreshToken());

        List<MvcTestResult> results;
        try (ExecutorService threads = Executors.newFixedThreadPool(6)) {
            results = threads.invokeAll(Collections.nCopies(6, refresh)).stream().map(SessionTests::valueOf).toList();
        }

        // Tabs share one cookie jar: whichever answer arrives last, the jar holds the right token.
        assertThat(results).allSatisfy(r -> assertThat(r).hasStatusOk());
        List<String> cookies = results.stream().map(r -> toLogin(r).refreshToken()).distinct().toList();
        assertThat(cookies).hasSize(1);
        assertThat(browser.refresh(cookies.getFirst())).hasStatusOk();
    }

    @Test
    void expiredUnknownAndMissingTokensAreRefused() {
        Login login = browser.registerNewUser();
        jdbc.update("UPDATE refresh_tokens SET created_at = now() - interval '8 days', "
                + "expires_at = now() - interval '1 day' WHERE user_id = ?", login.userId());

        assertThat(browser.refresh(login.refreshToken())).hasStatus(401);
        assertThat(browser.refresh("made-up-token")).hasStatus(401);
        assertThat(mvc.post().uri("/api/v1/auth/refresh")).hasStatus(401);

        sessions.deleteExpiredTokens();
        assertThat(sessionRows(login)).isZero();
    }

    @Test
    void refreshIgnoresAnExpiredAccessToken() {
        Login login = browser.registerNewUser();

        assertThat(mvc.post().uri("/api/v1/auth/refresh")
                .header("Authorization", "Bearer expired.or.broken")
                .cookie(new jakarta.servlet.http.Cookie("refresh_token", login.refreshToken()))).hasStatusOk();
    }

    @Test
    void logoutEndsOnlyThisBrowser() {
        Login laptop = browser.registerNewUser();
        Login phone = browser.loginAs(laptop.email(), PASSWORD);

        MvcTestResult result = browser.logout(laptop.refreshToken());

        assertThat(result).hasStatus(204);
        assertThat(result.getResponse().getHeader("Set-Cookie")).contains("refresh_token=;", "Max-Age=0");
        assertThat(browser.refresh(laptop.refreshToken())).hasStatus(401);
        assertThat(browser.refresh(phone.refreshToken())).hasStatusOk();
        assertThat(mvc.post().uri("/api/v1/auth/logout")).hasStatus(204);
    }

    @Test
    void logoutEndsTheWholeLoginEvenForARepeatedRefresh() {
        Login login = browser.registerNewUser();
        Login now = toLogin(browser.refresh(login.refreshToken()));

        assertThat(browser.logout(now.refreshToken())).hasStatus(204);

        assertThat(sessionRows(login)).isZero();
        // A moment ago this token could be repeated; after logout it must not bring the login back.
        assertThat(browser.refresh(login.refreshToken())).hasStatus(401);
        assertThat(browser.refresh(now.refreshToken())).hasStatus(401);
    }

    @Test
    void logoutWaitsForARunningRefreshAndEndsItToo() throws Exception {
        Login login = browser.registerNewUser();

        try (ExecutorService threads = Executors.newSingleThreadExecutor()) {
            // The refresh has saved its new token but not committed yet when the logout arrives.
            Future<MvcTestResult> logout = transactions.execute(status -> {
                sessions.refresh(login.refreshToken());
                entityManager.flush();
                Future<MvcTestResult> started = threads.submit(() -> browser.logout(login.refreshToken()));
                waitUntilSomeoneIsBlocked();
                return started;
            });
            assertThat(logout.get()).hasStatus(204);
        }

        assertThat(sessionRows(login)).isZero();
    }

    @Test
    void changingThePasswordLogsOutOtherDevicesButNotThisOne() {
        Login laptop = browser.registerNewUser();
        Login phone = browser.loginAs(laptop.email(), PASSWORD);

        MvcTestResult result = browser.changePassword(laptop.accessToken(), PASSWORD, NEW_PASSWORD);

        assertThat(result).hasStatusOk();
        assertThat(browser.login(laptop.email(), PASSWORD)).hasStatus(401);
        assertThat(browser.login(laptop.email(), NEW_PASSWORD)).hasStatusOk();
        // The phone still has its old token and tries it. That must not look like theft.
        assertThat(browser.refresh(phone.refreshToken())).hasStatus(401);
        assertThat(browser.refresh(toLogin(result).refreshToken())).hasStatusOk();
    }

    @Test
    void changingThePasswordNeedsTheCurrentOne() {
        Login login = browser.registerNewUser();

        MvcTestResult wrong = browser.changePassword(login.accessToken(), "not my password", NEW_PASSWORD);
        assertThat(wrong).hasStatus(400);
        assertThat(wrong).bodyJson().extractingPath("$.errors[0].field").isEqualTo("currentPassword");

        MvcTestResult weak = browser.changePassword(login.accessToken(), PASSWORD, "short");
        assertThat(weak).hasStatus(400);
        assertThat(weak).bodyJson().extractingPath("$.errors[0].field").isEqualTo("newPassword");

        assertThat(browser.login(login.email(), PASSWORD)).hasStatusOk();
    }

    @Test
    void disabledAccountLosesAccess() {
        Login login = browser.registerNewUser();
        jdbc.update("UPDATE users SET status = 'DISABLED' WHERE id = ?", login.userId());

        assertThat(browser.refresh(login.refreshToken())).hasStatus(401);
        assertThat(browser.get("/api/v1/users/me", login.accessToken())).hasStatus(401);
        assertThat(browser.changePassword(login.accessToken(), PASSWORD, NEW_PASSWORD)).hasStatus(401);
    }

    private void pretendTokensWereUsedAMinuteAgo(Login login) {
        jdbc.update("UPDATE refresh_tokens SET revoked_at = revoked_at - interval '1 minute' "
                + "WHERE user_id = ? AND revoked_at IS NOT NULL", login.userId());
    }

    /** Waits until another database connection is stuck behind a lock that we hold. */
    private void waitUntilSomeoneIsBlocked() {
        for (int i = 0; i < 100; i++) {
            if (jdbc.queryForObject("SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) > 0) {
                return;
            }
            LockSupport.parkNanos(Duration.ofMillis(50).toNanos());
        }
        throw new AssertionError("The logout never had to wait for the refresh");
    }

    private Integer sessionRows(Login login) {
        return jdbc.queryForObject(
                "SELECT count(*) FROM refresh_tokens WHERE user_id = ?", Integer.class, login.userId());
    }

    private static MvcTestResult valueOf(Future<MvcTestResult> future) {
        try {
            return future.get();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
