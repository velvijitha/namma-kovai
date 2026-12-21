package com.nammakovai.submission.dto;

import static com.nammakovai.common.validation.Texts.clean;

import jakarta.validation.constraints.Size;

/** @param note shown to the visitor who sent the suggestion */
public record ReviewDecision(@Size(max = 500) String note) {

    public ReviewDecision {
        note = clean(note);
    }
}
