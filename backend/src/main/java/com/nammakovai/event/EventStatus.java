package com.nammakovai.event;

/** DRAFT and ARCHIVED are hidden. POSTPONED and CANCELLED stay visible with a clear label. */
public enum EventStatus {
    DRAFT, PUBLISHED, POSTPONED, CANCELLED, ARCHIVED;

    public boolean isPublic() {
        return this == PUBLISHED || this == POSTPONED || this == CANCELLED;
    }
}
