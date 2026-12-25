package com.nammakovai.admin;

import com.nammakovai.category.Section;
import java.time.Instant;
import java.util.List;

/**
 * The numbers on the first page of the dashboard. Counts only: it never says who opened or saved a place.
 *
 * @param mostOpened places in the "recently viewed" list of the most people
 * @param mostSaved  places saved by the most people
 */
public record AdminOverview(Waiting waiting, Totals totals, List<SectionHealth> sections,
        List<PopularPlace> mostOpened, List<PopularPlace> mostSaved) {

    /** Work for an administrator. oldestSuggestion is null when nothing waits. */
    public record Waiting(long suggestions, Instant oldestSuggestion, long draftPlaces, long draftEvents) {
    }

    /** "New" means in the last 30 days. */
    public record Totals(long places, long archivedPlaces, long upcomingEvents, long users, long newUsers,
            long reviews, long newReviews, long hiddenReviews, long saves) {
    }

    /** How complete the public listings of one section are. */
    public record SectionHealth(Section section, long listings, long withPhoto, long withDetails, long checked) {
    }

    public record PopularPlace(Long id, String name, long people) {
    }
}
