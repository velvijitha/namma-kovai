package com.nammakovai.osm;

import java.time.Instant;
import java.util.List;

/**
 * The result of one OpenStreetMap check, as the admin API shows it.
 *
 * @param mapDate       how fresh OpenStreetMap's data was
 * @param elements      named places in the answer
 * @param added         new places we created
 * @param alreadyListed places we already had (same OpenStreetMap entry)
 * @param duplicates    left out: a place with the same name is already listed right there
 * @param notSorted     left out: no category of ours fits, or the name has no English letters
 * @param failed        left out: the details broke one of our rules (see the log)
 * @param addedPlaces   the first 200 places added (the audit log has every one)
 * @param missingPlaces places we took from OpenStreetMap that are not on the map any more:
 *                      maybe closed, maybe just edited. An admin should check them.
 */
public record OsmSyncRun(Long id, Trigger trigger, Status status, Long requestedBy, Instant startedAt,
        Instant finishedAt, Instant mapDate, int elements, int added, int alreadyListed, int duplicates, int notSorted,
        int failed, List<PlaceRef> addedPlaces, List<PlaceRef> missingPlaces, String message) {

    public enum Trigger {
        /** The weekly schedule. */
        SCHEDULE,
        /** An admin pressed "run now". */
        ADMIN
    }

    public enum Status {
        SUCCEEDED,
        /** Nothing was changed; message says why. */
        FAILED
    }

    public record PlaceRef(Long id, String slug, String name, String source) {
    }
}
