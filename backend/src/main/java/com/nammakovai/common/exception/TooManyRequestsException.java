package com.nammakovai.common.exception;

import java.time.Duration;

/** Somebody tried something too often. Becomes HTTP 429 and says how long to wait. */
public class TooManyRequestsException extends RuntimeException {

    private final long seconds;

    public TooManyRequestsException(Duration wait) {
        super("Too many attempts. Please try again in " + inWords(wait) + ".");
        this.seconds = Math.max(1, wait.toSeconds());
    }

    /** For the Retry-After header. */
    public long getSeconds() {
        return seconds;
    }

    private static String inWords(Duration wait) {
        long minutes = (wait.toSeconds() + 59) / 60;
        return minutes <= 1 ? "a minute" : minutes + " minutes";
    }
}
