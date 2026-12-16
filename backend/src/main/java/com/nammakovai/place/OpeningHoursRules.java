package com.nammakovai.place;

import com.nammakovai.place.dto.OpeningHours.Slot;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Finds opening hours that cannot be true, such as 09:00-13:00 and 12:00-18:00 on one day. */
final class OpeningHoursRules {

    private static final int DAY = 24 * 60;
    private static final int WEEK = 7 * DAY;

    private OpeningHoursRules() {
    }

    /** Counts in minutes since Monday 00:00, so slots that run past midnight need no special case. */
    static Optional<String> problemWith(List<Slot> slots) {
        for (Slot slot : slots) {
            if (slot.opensAt().equals(slot.closesAt()) && !slot.opensAt().equals(LocalTime.MIDNIGHT)) {
                return Optional.of("has a slot that opens and closes at the same time (use 00:00 to 00:00 for all day)");
            }
        }
        List<Slot> sorted = slots.stream().sorted(Comparator.comparingInt(OpeningHoursRules::start)).toList();
        for (int i = 0; i < sorted.size(); i++) {
            Slot slot = sorted.get(i);
            // After the last slot of the week comes the first one again.
            int nextStart = i + 1 < sorted.size() ? start(sorted.get(i + 1)) : start(sorted.getFirst()) + WEEK;
            if (start(slot) + length(slot) > nextStart) {
                return Optional.of("has slots that overlap (check " + slot.day() + ")");
            }
        }
        return Optional.empty();
    }

    private static int start(Slot slot) {
        return (slot.day().getValue() - 1) * DAY + minutes(slot.opensAt());
    }

    private static int length(Slot slot) {
        int length = minutes(slot.closesAt()) - minutes(slot.opensAt());
        return length > 0 ? length : length + DAY;
    }

    private static int minutes(LocalTime time) {
        return time.toSecondOfDay() / 60;
    }
}
