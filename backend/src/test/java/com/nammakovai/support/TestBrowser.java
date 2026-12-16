package com.nammakovai.support;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.io.UnsupportedEncodingException;
import java.util.UUID;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Sends the requests a browser would send, so the tests read like a story. */
@TestComponent
public class TestBrowser {

    public static final String PASSWORD = "correct horse battery";
    private static final String COOKIE = "refresh_token";

    private final MockMvcTester mvc;

    public TestBrowser(MockMvcTester mvc) {
        this.mvc = mvc;
    }

    /** One logged-in browser: its access token and its refresh cookie. */
    public record Login(Integer userId, String email, String accessToken, String refreshToken) {
    }

    /** All tests share one database, so every test uses its own e-mail address. */
    public static String newEmail() {
        return "user-" + UUID.randomUUID() + "@test.example";
    }

    public Login registerNewUser() {
        return toLogin(register(newEmail(), PASSWORD, "Test User"));
    }

    public Login loginAs(String email, String password) {
        return toLogin(login(email, password));
    }

    public MvcTestResult register(String email, String password, String displayName) {
        return postJson("/api/v1/auth/register", """
                {"email": "%s", "password": "%s", "displayName": "%s"}""".formatted(email, password, displayName));
    }

    public MvcTestResult login(String email, String password) {
        return postJson("/api/v1/auth/login", """
                {"email": "%s", "password": "%s"}""".formatted(email, password));
    }

    public MvcTestResult refresh(String refreshToken) {
        return mvc.post().uri("/api/v1/auth/refresh").cookie(new Cookie(COOKIE, refreshToken)).exchange();
    }

    public MvcTestResult logout(String refreshToken) {
        return mvc.post().uri("/api/v1/auth/logout").cookie(new Cookie(COOKIE, refreshToken)).exchange();
    }

    public MvcTestResult changePassword(String accessToken, String currentPassword, String newPassword) {
        return mvc.put().uri("/api/v1/users/me/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"currentPassword": "%s", "newPassword": "%s"}""".formatted(currentPassword, newPassword))
                .exchange();
    }

    public MvcTestResult get(String uri, String accessToken) {
        return mvc.get().uri(uri).header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken).exchange();
    }

    public MvcTestResult postJson(String uri, String json) {
        return mvc.post().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    public static Login toLogin(MvcTestResult result) {
        String json = body(result);
        return new Login(JsonPath.read(json, "$.user.id"), JsonPath.read(json, "$.user.email"),
                JsonPath.read(json, "$.accessToken"), result.getResponse().getCookie(COOKIE).getValue());
    }

    public static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (UnsupportedEncodingException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
