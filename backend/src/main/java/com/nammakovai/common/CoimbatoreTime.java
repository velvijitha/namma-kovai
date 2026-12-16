package com.nammakovai.common;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Dates that people type and read are dates in Coimbatore. Servers usually run on UTC,
 * where "today" starts 5.5 hours later, so we always name the time zone.
 */
public final class CoimbatoreTime {

    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private CoimbatoreTime() {
    }

    public static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    public static Instant startOf(LocalDate date) {
        return date == null ? null : date.atStartOfDay(ZONE).toInstant();
    }

    public static LocalDate dateOf(Instant instant) {
        return instant == null ? null : instant.atZone(ZONE).toLocalDate();
    }
}
