package com.nammakovai.auth;

import static com.nammakovai.support.TestBrowser.PASSWORD;
import static com.nammakovai.support.TestBrowser.newAddress;
import static com.nammakovai.support.TestBrowser.newEmail;
import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.security.Limit;
import com.nammakovai.security.RateLimiter;
import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestBrowser.Login;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Nobody can try passwords until one fits, and nobody is locked out by somebody else's attempts. */
@IntegrationTest
class GuessingTests {

    @Autowired
    private TestBrowser browser;

    @Autowired
    private RateLimiter limiter;

    @Test
    void afterTenWrongPasswordsEvenTheRightOneHasToWait() {
        String email = browser.registerNewUser().email();
        String otherAccount = browser.registerNewUser().email();
        String here = newAddress();
        for (int i = 1; i <= 10; i++) {
            assertThat(browser.loginFrom(here, email, "wrong password " + i)).hasStatus(401);
        }

        MvcTestResult refused = browser.loginFrom(here, email, PASSWORD);
        assertThat(refused).hasStatus(429);
        assertThat(refused).bodyJson().extractingPath("$.detail")
                .isEqualTo("Too many attempts. Please try again in 15 minutes.");
        assertThat(Integer.parseInt(refused.getResponse().getHeader("Retry-After"))).isBetween(800, 900);

        // The owner at home, and other people at this address, notice nothing.
        assertThat(browser.loginFrom(newAddress(), email, PASSWORD)).hasStatusOk();
        assertThat(browser.loginFrom(here, otherAccount, PASSWORD)).hasStatusOk();
    }

    @Test
    void anUnknownEmailIsLimitedInTheSameWay() {
        // Otherwise the limit would reveal which e-mail addresses have an account.
        String nobody = newEmail();
        String here = newAddress();
        for (int i = 1; i <= 10; i++) {
            assertThat(browser.loginFrom(here, nobody, PASSWORD)).hasStatus(401);
        }
        assertThat(browser.loginFrom(here, nobody, PASSWORD)).hasStatus(429);
    }

    @Test
    void theRightPasswordStartsTheCountAgain() {
        String email = browser.registerNewUser().email();
        String here = newAddress();
        for (int round = 1; round <= 2; round++) {
            for (int i = 1; i <= 9; i++) {
                assertThat(browser.loginFrom(here, email, "wrong password")).hasStatus(401);
            }
            assertThat(browser.loginFrom(here, email, PASSWORD)).as("round " + round).hasStatusOk();
        }
    }

    @Test
    void manyGuessesAtTheSameMomentAreCountedToo() throws Exception {
        String email = browser.registerNewUser().email();
        String here = newAddress();
        Callable<Integer> guess = () -> browser.loginFrom(here, email, "wrong password").getResponse().getStatus();
        try (ExecutorService people = Executors.newFixedThreadPool(8)) {
            List<Integer> answers = people.invokeAll(java.util.Collections.nCopies(40, guess)).stream()
                    .map(GuessingTests::result).toList();
            assertThat(answers).filteredOn(status -> status == 401).hasSize(10);
            assertThat(answers).filteredOn(status -> status == 429).hasSize(30);
        }
    }

    @Test
    void guessesFromManyComputersAreLimitedPerAccount() {
        String email = browser.registerNewUser().email();
        use(Limit.LOGIN_ACCOUNT, email, 100);
        assertThat(browser.login(email, PASSWORD)).hasStatus(429);
        // The address is written differently, but it is the same account.
        assertThat(browser.login(" " + email.toUpperCase(), PASSWORD)).hasStatus(429);
    }

    @Test
    void onePasswordForManyAccountsIsLimitedPerAddress() {
        String here = newAddress();
        use(Limit.LOGIN_ADDRESS, here, 200);
        assertThat(browser.loginFrom(here, newEmail(), "Summer holidays")).hasStatus(429);
        assertThat(browser.loginFrom(newAddress(), newEmail(), "Summer holidays")).hasStatus(401);
    }

    @Test
    void oneAddressCannotCreateAccountsWithoutEnd() {
        String here = newAddress();
        assertThat(browser.registerFrom(here, newEmail(), PASSWORD, "First")).hasStatus(201);
        use(Limit.REGISTER, here, 49);
        assertThat(browser.registerFrom(here, newEmail(), PASSWORD, "Too many")).hasStatus(429);
        assertThat(browser.registerFrom(newAddress(), newEmail(), PASSWORD, "Somebody else")).hasStatus(201);
    }

    @Test
    void theCurrentPasswordCannotBeGuessedOnAnUnlockedComputer() {
        Login owner = browser.registerNewUser();
        for (int i = 1; i <= 10; i++) {
            assertThat(browser.changePassword(owner.accessToken(), "a guess " + i, "my brand new secret"))
                    .hasStatus(400);
        }
        assertThat(browser.changePassword(owner.accessToken(), PASSWORD, "my brand new secret")).hasStatus(429);
        assertThat(browser.login(owner.email(), PASSWORD)).as("nothing was changed").hasStatusOk();
    }

    private void use(Limit limit, String who, int times) {
        for (int i = 0; i < times; i++) {
            limiter.check(limit, who);
        }
    }

    private static Integer result(Future<Integer> answer) {
        try {
            return answer.get();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
