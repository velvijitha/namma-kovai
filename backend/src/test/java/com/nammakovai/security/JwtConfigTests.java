package com.nammakovai.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** The app must refuse to start with a missing or weak signing key. */
class JwtConfigTests {

    // Spring passes the text "${JWT_SECRET}" through unchanged when the variable is not set.
    @ParameterizedTest
    @ValueSource(strings = {"${JWT_SECRET}", "secret", "dG9vLXNob3J0", "not base64 at all!"})
    void weakKeysAreRefused(String secret) {
        assertThatIllegalStateException()
                .isThrownBy(() -> new JwtConfig().jwtKey(withSecret(secret)))
                .withMessageContaining("JWT_SECRET");
    }

    @Test
    void aLongRandomKeyIsAccepted() {
        assertThat(new JwtConfig().jwtKey(withSecret("MDEyMzQ1Njc4OTAxMjM0NTY3ODkwMTIzNDU2Nzg5MDE=")).getEncoded())
                .hasSize(32);
    }

    private static AppSecurityProperties withSecret(String secret) {
        return new AppSecurityProperties(secret, "namma-kovai", Duration.ofMinutes(15), Duration.ofDays(7), true);
    }
}
