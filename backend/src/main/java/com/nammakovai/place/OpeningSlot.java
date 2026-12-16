package com.nammakovai.place;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Converter;
import jakarta.persistence.Embeddable;
import java.time.DayOfWeek;
import java.time.LocalTime;

/**
 * One opening period, e.g. Monday 09:00 to 13:00. A day may have several. If closesAt is
 * earlier than opensAt it closes after midnight, and 00:00 to 00:00 means open 24 hours.
 */
@Embeddable
public record OpeningSlot(
        @Column(name = "day_of_week", nullable = false) @Convert(converter = DayConverter.class) DayOfWeek day,
        @Column(name = "opens_at", nullable = false) LocalTime opensAt,
        @Column(name = "closes_at", nullable = false) LocalTime closesAt) {

    /** Stores Monday as 1 ... Sunday as 7. By default Java enums would start at 0. */
    @Converter
    public static class DayConverter implements AttributeConverter<DayOfWeek, Integer> {

        @Override
        public Integer convertToDatabaseColumn(DayOfWeek day) {
            return day == null ? null : day.getValue();
        }

        @Override
        public DayOfWeek convertToEntityAttribute(Integer number) {
            return number == null ? null : DayOfWeek.of(number);
        }
    }
}
