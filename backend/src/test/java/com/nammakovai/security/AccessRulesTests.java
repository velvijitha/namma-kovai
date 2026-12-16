package com.nammakovai.security;

import static com.nammakovai.support.TestBrowser.PASSWORD;
import static com.nammakovai.support.TestBrowser.toLogin;
import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.IntegrationTest;
import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestBrowser.Login;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Who may open what, and whether fake access tokens are refused. */
@IntegrationTest
class AccessRulesTests {

    private static final String ME = "/api/v1/users/me";
    private static final String ADMIN_PAGE = "/api/v1/admin/anything";

    @Autowired
    private TestBrowser browser;

    @Autowired
    private MockMvcTester mvc;

    @Autowired
    private JwtEncoder realEncoder;

    @Test
    void visitorsCanReadPublicPages() {
        assertThat(mvc.get().uri("/api/v1/categories")).hasStatusOk();
        assertThat(mvc.get().uri("/actuator/health")).hasStatusOk();
    }

    @Test
    void visitorsAreAskedToLogInEverywhereElse() {
        for (String uri : List.of(ME, ADMIN_PAGE, "/api/v1/not-built-yet", "/actuator/env")) {
            MvcTestResult result = mvc.get().uri(uri).exchange();
            assertThat(result).as(uri).hasStatus(401)
                    .hasContentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)
                    .hasHeader("WWW-Authenticate", "Bearer");
            assertThat(result).bodyJson().extractingPath("$.requestId").asString().isNotBlank();
        }
        // Reading categories is public. Writing to them is not.
        assertThat(browser.postJson("/api/v1/categories", "{}")).hasStatus(401);
    }

    @Test
    void citizensCannotOpenAdminPages() {
        MvcTestResult result = browser.get(ADMIN_PAGE, browser.registerNewUser().accessToken());

        assertThat(result).hasStatus(403);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("You do not have permission to do this.");
    }

    @Test
    void administratorsPassTheAdminRule() {
        Login admin = browser.loginAs("admin@test.example", "test-admin-password");

        // 404 and not 403: the rule lets them in, but no such page exists yet.
        assertThat(browser.get(ADMIN_PAGE, admin.accessToken())).hasStatus(404);
        assertThat(browser.get(ME, admin.accessToken())).hasStatusOk()
                .bodyJson().extractingPath("$.roles").asArray().containsExactly("CITIZEN", "ADMIN");
    }

    @Test
    void profileShowsAndChangesOnlyMyOwnData() {
        Login login = toLogin(browser.register(TestBrowser.newEmail(), PASSWORD, "Before"));

        MvcTestResult changed = mvc.patch().uri(ME).header("Authorization", "Bearer " + login.accessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\": \" தமிழ் Name \", \"email\": \"hacker@test.example\", \"roles\": [\"ADMIN\"]}")
                .exchange();

        assertThat(changed).hasStatusOk();
        MvcTestResult profile = browser.get(ME, login.accessToken());
        assertThat(profile).bodyJson().extractingPath("$.displayName").isEqualTo("தமிழ் Name");
        assertThat(profile).bodyJson().extractingPath("$.email").isEqualTo(login.email());
        assertThat(profile).bodyJson().extractingPath("$.roles").asArray().containsExactly("CITIZEN");
        assertThat(TestBrowser.body(profile)).doesNotContainIgnoringCase("password").doesNotContain("$2a$");
    }

    @Test
    void fakeAccessTokensAreRefused() {
        Login citizen = browser.registerNewUser();
        String userId = citizen.userId().toString();
        Instant now = Instant.now();
        JwtEncoder attacker = new NimbusJwtEncoder(new ImmutableSecret<>(new SecretKeySpec(
                "an-attacker-guessing-a-secret-key!!".getBytes(StandardCharsets.UTF_8), "HmacSHA256")));

        // First prove that the helper makes valid tokens, so the failures below mean something.
        assertThat(browser.get(ME, token(realEncoder, "namma-kovai", userId, now.plusSeconds(60)))).hasStatusOk();

        assertThat(browser.get(ME, token(attacker, "namma-kovai", userId, now.plusSeconds(60))))
                .as("signed with another key").hasStatus(401);
        assertThat(browser.get(ME, token(realEncoder, "namma-kovai", userId, now.minusSeconds(120))))
                .as("expired").hasStatus(401);
        assertThat(browser.get(ME, token(realEncoder, "someone-else", userId, now.plusSeconds(60))))
                .as("wrong issuer").hasStatus(401);
        assertThat(browser.get(ADMIN_PAGE, withAdminRole(citizen.accessToken())))
                .as("role changed after signing").hasStatus(401);
        assertThat(browser.get(ADMIN_PAGE, unsigned(userId, now.plusSeconds(60))))
                .as("algorithm 'none'").hasStatus(401);
        assertThat(browser.get(ME, "garbage")).as("not a token").hasStatus(401);
    }

    private static String token(JwtEncoder encoder, String issuer, String userId, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(issuer).subject(userId)
                .issuedAt(expiresAt.minusSeconds(900)).expiresAt(expiresAt)
                .claim("roles", List.of("CITIZEN")).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    private static String withAdminRole(String token) {
        String[] parts = token.split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        assertThat(payload).contains("CITIZEN");
        return parts[0] + "." + encode(payload.replace("CITIZEN", "ADMIN")) + "." + parts[2];
    }

    private static String unsigned(String userId, Instant expiresAt) {
        return encode("{\"alg\":\"none\"}") + "." + encode("""
                {"iss":"namma-kovai","sub":"%s","roles":["ADMIN"],"exp":%d}""".formatted(
                userId, expiresAt.getEpochSecond())) + ".";
    }

    private static String encode(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }
}
