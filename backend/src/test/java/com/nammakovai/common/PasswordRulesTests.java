package com.nammakovai.common;

import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.common.validation.PasswordRules;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PasswordRulesTests {

    @ParameterizedTest
    @ValueSource(strings = {"1234567890", "9876543210", "12-08-2005 12", "password123", "Password@2026", "P a s s w o r d 1",
            "qwertyuiop", "Admin@12345", "iloveyou143", "kovai12345", "nammakovai", "Namma Kovai 2026", "aaaaaaaaaaaa",
            "abababababab", "1q2w3e4r5t"})
    void refusesWhatGuessingProgramsTryFirst(String password) {
        assertThat(PasswordRules.problemWith(password)).get().asString().startsWith("is too easy to guess");
    }

    @ParameterizedTest
    @ValueSource(strings = {"correct horse battery", "my kovai bus is late", "blue-idli-monsoon", "Tr0ub4dor&3x",
            "மழை நல்லது தம்பி", "password manager made this", "x7#Qp2!vLm"})
    void acceptsTheRest(String password) {
        assertThat(PasswordRules.problemWith(password)).isEmpty();
    }
}
