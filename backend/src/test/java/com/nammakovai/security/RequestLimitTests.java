package com.nammakovai.security;

import static com.nammakovai.support.TestBrowser.newAddress;
import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestAdmin;
import com.nammakovai.support.TestBrowser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** A program that sends requests without end is stopped, and only that program. */
@IntegrationTest
class RequestLimitTests {

    private static final String PAGE = "/api/v1/areas";

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private TestBrowser browser;

    @Autowired
    private TestAdmin admin;

    @Autowired
    private RateLimiter limiter;

    @Test
    void aVisitorWhoSendsTooManyRequestsHasToWait() {
        String here = newAddress();
        assertThat(visit(PAGE, here)).hasStatusOk();
        use(here, 1199);

        MvcTestResult refused = visit(PAGE, here);
        assertThat(refused).hasStatus(429);
        assertThat(refused).bodyJson().extractingPath("$.detail").asString().startsWith("Too many");
        assertThat(refused).bodyJson().extractingPath("$.requestId").asString().isNotBlank();
        assertThat(Integer.parseInt(refused.getResponse().getHeader(HttpHeaders.RETRY_AFTER))).isBetween(1, 60);

        assertThat(visit("/api/v1/no-such-page", here)).as("every other page too").hasStatus(429);
        assertThat(visit("/media/no-such-photo.jpg", here)).as("photos are not counted").hasStatus(404);
        assertThat(visit(PAGE, newAddress())).as("somebody else").hasStatusOk();
    }

    @Test
    void aMemberIsCountedByAccountAndNotByAddress() {
        var member = browser.registerNewUser();
        int id = JsonPath.read(TestBrowser.body(browser.get("/api/v1/users/me", member.accessToken())), "$.id");
        use("user " + id, 1199);
        assertThat(browser.get(PAGE, member.accessToken())).as("from a new address").hasStatus(429);
        assertThat(browser.get(PAGE, browser.registerNewUser().accessToken())).as("another member").hasStatusOk();
    }

    @Test
    void administratorsAreNotStoppedWhileTheyWork() {
        use("user 1", 1200);
        assertThat(admin.get("/overview")).hasStatusOk();
    }

    private MvcTestResult visit(String path, String address) {
        return mvc.get().uri(path).remoteAddress(address).exchange();
    }

    private void use(String who, int times) {
        for (int i = 0; i < times; i++) {
            limiter.check(Limit.REQUESTS, who);
        }
    }
}
