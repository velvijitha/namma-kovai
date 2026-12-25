package com.nammakovai.common.validation;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/** The one place that says which passwords we accept. */
public final class PasswordRules {

    public static final int MIN_LENGTH = 10;

    /** BCrypt only reads the first 72 bytes. Longer passwords would be cut off silently. */
    public static final int MAX_BYTES = 72;

    /**
     * What guessing programs try first: only digits (phone numbers and birthdays too), or the most
     * common words with digits behind them, like "Password@2026" or "kovai12345".
     */
    private static final Pattern EASY = Pattern.compile("(?:password|passw0rd|qwerty|uiop|asdfghjkl|admin|welcome"
            + "|iloveyou|letmein|changeme|abcd|1q2w3e4r5t|1qaz2wsx|namma|kovai|coimbatore)*[0-9]*");

    private static final int MIN_DIFFERENT = 5;

    private PasswordRules() {
    }

    /** @return what is wrong with the password, or empty if it is fine */
    public static Optional<String> problemWith(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            return Optional.of("must have at least " + MIN_LENGTH + " characters");
        }
        // Counted in bytes, because one Tamil letter or emoji needs 3 to 4 bytes.
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return Optional.of("is too long (at most 72 English letters, or about 24 Tamil letters)");
        }
        if (easyToGuess(password)) {
            return Optional.of("is too easy to guess. Try three or four words that do not belong together");
        }
        return Optional.empty();
    }

    private static boolean easyToGuess(String password) {
        String lettersAndDigits = password.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N}]", "");
        return password.codePoints().distinct().count() < MIN_DIFFERENT || EASY.matcher(lettersAndDigits).matches();
    }
}
