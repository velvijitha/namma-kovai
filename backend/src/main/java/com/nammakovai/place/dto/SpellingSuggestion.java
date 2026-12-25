package com.nammakovai.place.dto;

/** @param text the search with its typing mistakes corrected, or null when we have no better idea */
public record SpellingSuggestion(String text) {
}
