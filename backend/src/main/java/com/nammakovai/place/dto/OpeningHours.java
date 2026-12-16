package com.nammakovai.place.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.common.validation.Texts;
import com.nammakovai.place.OpeningSlot;
import com.nammakovai.place.Place;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;

/**
 * Opening hours together with the proof for them. Both directions use this shape: admins
 * send it and visitors receive it. A day without a slot is a closed day.
 */
public record OpeningHours(
        @NotNull LocalDate verifiedOn,
        @NotNull @Size(max = 500) String source,
        @NotEmpty @Size(max = 30) List<@NotNull @Valid Slot> slots) {

    public OpeningHours {
        source = Texts.clean(source);
    }

    /** "09:00" to "13:00". Closing earlier than opening = after midnight. 00:00 to 00:00 = all day. */
    public record Slot(
            @NotNull DayOfWeek day,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime opensAt,
            @NotNull @JsonFormat(pattern = "HH:mm") LocalTime closesAt) {
    }

    /** Null when the hours were never verified: we show nothing rather than a guess. */
    public static OpeningHours from(Place place) {
        if (place.getHoursVerifiedAt() == null) {
            return null;
        }
        List<Slot> slots = place.getOpeningSlots().stream()
                .sorted(Comparator.comparing(OpeningSlot::day).thenComparing(OpeningSlot::opensAt))
                .map(slot -> new Slot(slot.day(), slot.opensAt(), slot.closesAt()))
                .toList();
        return new OpeningHours(CoimbatoreTime.dateOf(place.getHoursVerifiedAt()), place.getHoursSource(), slots);
    }
}
