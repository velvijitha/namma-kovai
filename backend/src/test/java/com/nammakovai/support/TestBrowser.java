package com.nammakovai.support;

import com.jayway.jsonpath.JsonPath;
import jakarta.servlet.http.Cookie;
import java.io.UnsupportedEncodingException;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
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

    /** Like in real life, every browser has its own internet address, so nobody uses up the attempts of others. */
    public static String newAddress() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return "10.%d.%d.%d".formatted(random.nextInt(256), random.nextInt(256), random.nextInt(256));
    }

    public Login registerNewUser() {
        return toLogin(register(newEmail(), PASSWORD, "Test User"));
    }

    public Login loginAs(String email, String password) {
        return toLogin(login(email, password));
    }

    public MvcTestResult register(String email, String password, String displayName) {
        return registerFrom(newAddress(), email, password, displayName);
    }

    public MvcTestResult registerFrom(String address, String email, String password, String displayName) {
        return postJsonFrom(address, "/api/v1/auth/register", """
                {"email": "%s", "password": "%s", "displayName": "%s"}""".formatted(email, password, displayName));
    }

    public MvcTestResult login(String email, String password) {
        return loginFrom(newAddress(), email, password);
    }

    public MvcTestResult loginFrom(String address, String email, String password) {
        return postJsonFrom(address, "/api/v1/auth/login", """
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
        return send(HttpMethod.GET, uri, accessToken, null);
    }

    public MvcTestResult post(String uri, String accessToken, String json) {
        return send(HttpMethod.POST, uri, accessToken, json);
    }

    public MvcTestResult put(String uri, String accessToken, String json) {
        return send(HttpMethod.PUT, uri, accessToken, json);
    }

    public MvcTestResult delete(String uri, String accessToken) {
        return send(HttpMethod.DELETE, uri, accessToken, null);
    }

    /** Without a token this is a visitor who is not logged in. */
    public MvcTestResult send(HttpMethod method, String uri, String accessToken, String json) {
        var request = mvc.method(method).uri(uri).remoteAddress(newAddress());
        if (accessToken != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken);
        }
        if (json != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return request.exchange();
    }

    public MvcTestResult postJson(String uri, String json) {
        return postJsonFrom(newAddress(), uri, json);
    }

    public MvcTestResult postJsonFrom(String address, String uri, String json) {
        return mvc.post().uri(uri).remoteAddress(address).contentType(MediaType.APPLICATION_JSON).content(json)
                .exchange();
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
