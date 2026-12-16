package com.nammakovai.place;

import static java.time.DayOfWeek.MONDAY;
import static java.time.DayOfWeek.SUNDAY;
import static java.time.DayOfWeek.TUESDAY;
import static org.assertj.core.api.Assertions.assertThat;

import com.nammakovai.place.dto.OpeningHours.Slot;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A plain unit test: no Spring and no database, so it runs in milliseconds. */
class OpeningHoursRulesTests {

    @Test
    void acceptsNormalWeeks() {
        assertNoProblem(slot(MONDAY, "09:00", "13:00"), slot(MONDAY, "13:00", "18:00"));
        assertNoProblem(slot(MONDAY, "18:00", "02:00"), slot(TUESDAY, "02:00", "04:00"));
        assertNoProblem(slot(MONDAY, "00:00", "00:00"), slot(TUESDAY, "00:00", "00:00"));
        assertNoProblem(slot(SUNDAY, "18:00", "02:00"), slot(MONDAY, "02:00", "10:00"));
    }

    @Test
    void findsOverlaps() {
        assertProblem(slot(MONDAY, "12:00", "18:00"), slot(MONDAY, "09:00", "13:00"));
        assertProblem(slot(MONDAY, "18:00", "02:00"), slot(TUESDAY, "01:00", "04:00"));
        assertProblem(slot(MONDAY, "00:00", "00:00"), slot(MONDAY, "09:00", "10:00"));
        assertProblem(slot(SUNDAY, "18:00", "02:00"), slot(MONDAY, "01:00", "10:00"));
        assertProblem(slot(MONDAY, "09:00", "13:00"), slot(MONDAY, "09:00", "14:00"));
    }

    @Test
    void refusesASlotWithoutLength() {
        assertProblem(slot(MONDAY, "09:00", "09:00"));
    }

    private static Slot slot(DayOfWeek day, String opens, String closes) {
        return new Slot(day, LocalTime.parse(opens), LocalTime.parse(closes));
    }

    private static void assertNoProblem(Slot... slots) {
        assertThat(OpeningHoursRules.problemWith(List.of(slots))).isEmpty();
    }

    private static void assertProblem(Slot... slots) {
        assertThat(OpeningHoursRules.problemWith(List.of(slots))).isPresent();
    }
}
