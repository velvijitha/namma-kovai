package com.nammakovai.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.support.TestBrowser;
import com.nammakovai.support.TestContainersConfig;
import java.io.IOException;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * The other tests hand their requests straight to Spring. These go through a real web server and
 * a real connection, because attackers send things that a normal browser never would. The
 * setting for the visitor's address is the one of production.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.forward-headers-strategy=native")
@ActiveProfiles("test")
@Import(TestContainersConfig.class)
@ExtendWith(OutputCaptureExtension.class)
class RealServerTests {

    @LocalServerPort
    private int port;

    @Autowired
    private RateLimiter limiter;

    @Test
    void brokenAddressesAreTheMistakeOfTheVisitor(CapturedOutput output) throws IOException {
        for (String query : new String[] {"q=%zz", "q=%ff%fe", "q=%"}) {
            assertThat(send("GET /api/v1/places?" + query, "")).as(query).startsWith("HTTP/1.1 400")
                    .contains("\"requestId\"").doesNotContain("Exception");
        }
        assertThat(output).doesNotContain("Unexpected error");
    }

    @Test
    void tooLargeRequestsAreRefused() throws IOException {
        int size = 300_000;
        assertThat(send("POST /api/v1/auth/login", "Content-Type: application/json\r\nContent-Length: " + size + "\r\n",
                " ".repeat(size))).startsWith("HTTP/1.1 413").contains("This request is too large.");
        // In pieces, without saying how much will come. "0" is the last piece.
        assertThat(send("POST /api/v1/auth/login", "Content-Type: application/json\r\nTransfer-Encoding: chunked\r\n",
                "0\r\n\r\n")).startsWith("HTTP/1.1 411");
    }

    @Test
    void nobodyListensToThirtyMegabytes() throws IOException {
        byte[] piece = new byte[100_000];
        int sent = 0;
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.getOutputStream().write(("POST /api/v1/auth/login HTTP/1.1\r\nHost: localhost\r\n"
                    + "Content-Type: application/json\r\nContent-Length: 30000000\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            for (int i = 0; i < 300; i++) {
                socket.getOutputStream().write(piece);
                sent += piece.length;
            }
        } catch (SocketException theServerHungUp) {
            // This is what we hope for.
        }
        assertThat(sent).isLessThan(30_000_000);
    }

    @Test
    void theMediaFolderDoesNotLeadToOtherFolders() throws IOException {
        for (String path : new String[] {"/media/../../.env", "/media/..%2f..%2f.env", "/media/%2e%2e/%2e%2e/.env",
                "/media/..%5c..%5cpom.xml", "/media/..;/..;/pom.xml", "/media//etc/passwd", "/media/%00.jpg"}) {
            assertThat(send("GET " + path, "")).as(path).matches("(?s)HTTP/1\\.1 40[0134] .*")
                    .doesNotContain("PASSWORD", "<project");
        }
    }

    @Test
    void differentSpellingsDoNotOpenTheAdminPages() throws IOException {
        for (String path : new String[] {"/api/v1/admin/overview", "/api/v1/admin/overview/", "/api/v1//admin/overview",
                "/api/v1/admin;a=b/overview", "/api/v1/ADMIN/overview", "/api/v1/places/../admin/overview",
                "/api/v1/%61dmin/overview", "/api/v1/auth/../admin/overview", "/api/v1/auth/%2e%2e/admin/overview"}) {
            assertThat(send("GET " + path, "")).as(path).matches("(?s)HTTP/1\\.1 40[014] .*").doesNotContain("waiting");
        }
    }

    @Test
    void anotherSpellingOfTheAddressDoesNotEscapeTheRequestLimit() throws IOException {
        String here = "X-Forwarded-For: 203.0.113.50\r\n";
        assertThat(send("GET /%61pi/v1/areas", here)).as("the same page").startsWith("HTTP/1.1 200");
        for (int i = 0; i < 1199; i++) {
            limiter.check(Limit.REQUESTS, "203.0.113.50");
        }
        assertThat(send("GET /%61pi/v1/areas", here)).startsWith("HTTP/1.1 429");
        assertThat(send("GET /api/v1/areas", here)).startsWith("HTTP/1.1 429");
    }

    @Test
    void everyAnswerForbidsGuessingTheTypeFramesAndStoring() throws IOException {
        assertThat(send("GET /api/v1/areas", "Origin: https://evil.example\r\n")).startsWith("HTTP/1.1 200")
                .containsIgnoringCase("X-Content-Type-Options: nosniff").containsIgnoringCase("X-Frame-Options: DENY")
                .containsIgnoringCase("no-store").doesNotContainIgnoringCase("Access-Control-Allow-Origin");
    }

    @Test
    void aVisitorCannotInventANewAddressForEveryGuess() throws IOException {
        String email = TestBrowser.newEmail();
        for (int i = 1; i <= 10; i++) {
            assertThat(guess(email, "198.51.100." + i + ", 203.0.113.7")).startsWith("HTTP/1.1 401");
        }
        // Nginx adds the real address at the end. What stands before it was sent by the visitor.
        assertThat(guess(email, "198.51.100.99, 203.0.113.7")).startsWith("HTTP/1.1 429").contains("Retry-After: ");
        assertThat(guess(email, "203.0.113.8")).startsWith("HTTP/1.1 401");
    }

    private String guess(String email, String forwardedFor) throws IOException {
        String json = "{\"email\": \"" + email + "\", \"password\": \"a guess\"}";
        return send("POST /api/v1/auth/login", "X-Forwarded-For: " + forwardedFor
                + "\r\nContent-Type: application/json\r\nContent-Length: " + json.length() + "\r\n", json);
    }

    private String send(String line, String headers) throws IOException {
        return send(line, headers, "");
    }

    /** Written by hand: Java's own HTTP client refuses to send broken requests. */
    private String send(String line, String headers, String body) throws IOException {
        try (Socket socket = new Socket("127.0.0.1", port)) {
            socket.setSoTimeout(10_000);
            socket.getOutputStream().write((line + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n" + headers + "\r\n" + body)
                    .getBytes(StandardCharsets.US_ASCII));
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
