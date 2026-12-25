package com.nammakovai.security;

import java.time.Duration;

/**
 * How often something may happen. The numbers per address are generous on purpose: everybody in a
 * college or an office often shares one internet address, and must not lock each other out.
 */
public enum Limit {

    /** Wrong passwords for one account from one address: forgotten, or somebody is guessing. */
    LOGIN(10, Duration.ofMinutes(15)),
    /** Log-ins to one account from anywhere, in case the guesses come from many computers. */
    LOGIN_ACCOUNT(100, Duration.ofHours(1)),
    /** Log-ins from one address, in case somebody tries one password on many accounts. */
    LOGIN_ADDRESS(200, Duration.ofMinutes(15)),
    /** New accounts from one address. */
    REGISTER(50, Duration.ofHours(1)),
    /** Wrong current passwords while changing it, on a computer somebody left unlocked. */
    CHANGE_PASSWORD(10, Duration.ofMinutes(15)),
    /** All requests of one user or visitor. Opening a page needs about 10. */
    REQUESTS(1200, Duration.ofMinutes(1));

    final int times;
    final Duration window;

    Limit(int times, Duration window) {
        this.times = times;
        this.window = window;
    }
}
