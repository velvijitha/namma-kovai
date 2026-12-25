package com.nammakovai.place;

/** The orders a list of places can have. */
public enum PlaceSort {
    /** The best match when something is searched; otherwise places with photos first, then by name. */
    SUGGESTED,
    NAME,
    NEWEST,
    /** Best reviews first. Places without a review come last. */
    RATING,
    /** Needs lat and lng. Places without a map pin are left out. */
    NEAREST
}
