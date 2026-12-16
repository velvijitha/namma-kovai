package com.nammakovai.auth;

import static com.nammakovai.support.TestBrowser.PASSWORD;
import static com.nammakovai.support.TestBrowser.toLogin;
import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestBrowser.Login;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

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

    @Test
    void refreshGivesNewTokensAndUsesUpTheOldOne() {
        Login first = browser.registerNewUser();

        MvcTestResult result = browser.refresh(first.refreshToken());

        assertThat(result).hasStatusOk();
        Login second = toLogin(result);
        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(browser.get("/api/v1/users/me", second.accessToken())).hasStatusOk();
        assertThat(browser.refresh(first.refreshToken())).hasStatus(401);
        assertThat(browser.refresh(second.refreshToken())).hasStatusOk();
    }

    @Test
    void oldTokenSentLaterIsTheftAndEndsEverySession() {
        Login laptop = browser.registerNewUser();
        Login phone = browser.loginAs(laptop.email(), PASSWORD);
        Login laptopNow = toLogin(browser.refresh(laptop.refreshToken()));
        pretendTokensWereUsedAMinuteAgo(laptop);

        assertThat(browser.refresh(laptop.refreshToken())).hasStatus(401);

        assertThat(sessionRows(laptop)).isZero();
        assertThat(browser.refresh(laptopNow.refreshToken())).hasStatus(401);
        assertThat(browser.refresh(phone.refreshToken())).hasStatus(401);
        // A new login must work normally, even if a dead token is sent once more.
        Login again = browser.loginAs(laptop.email(), PASSWORD);
        assertThat(browser.refresh(phone.refreshToken())).hasStatus(401);
        assertThat(browser.refresh(again.refreshToken())).hasStatusOk();
    }

    @Test
    void manyTabsRefreshingAtOnceKeepTheSessionAlive() throws Exception {
        Login login = browser.registerNewUser();
        Callable<MvcTestResult> refresh = () -> browser.refresh(login.refreshToken());

        List<MvcTestResult> results;
        try (ExecutorService threads = Executors.newFixedThreadPool(6)) {
            results = threads.invokeAll(Collections.nCopies(6, refresh)).stream().map(SessionTests::valueOf).toList();
        }

        List<MvcTestResult> winners = results.stream().filter(r -> r.getResponse().getStatus() == 200).toList();
        assertThat(winners).hasSize(1);
        assertThat(results).filteredOn(r -> r.getResponse().getStatus() == 401).hasSize(5)
                // A losing tab must not delete the cookie the winning tab just received.
                .allSatisfy(r -> assertThat(r.getResponse().getHeader("Set-Cookie")).isNull());
        assertThat(browser.refresh(toLogin(winners.getFirst()).refreshToken())).hasStatusOk();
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
