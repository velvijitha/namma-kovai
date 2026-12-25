package com.nammakovai.common;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** Small help for text typed into a search box. */
public final class SearchWords {

    /**
     * Every word of a search must be found, so words that say nothing about a place are left out:
     * "best biryani in Coimbatore" looks for "biryani". Every place here is in Coimbatore.
     */
    private static final Set<String> FILLERS = Set.of("a", "an", "and", "at", "best", "coimbatore", "for", "in", "me",
            "near", "nearby", "of", "on", "the", "to", "with");

    private SearchWords() {
    }

    /** @return the words that matter, or the text as it is when nothing else would be left; null stays null */
    public static String withoutFillers(String search) {
        if (search == null) {
            return null;
        }
        String rest = Arrays.stream(search.strip().split("\\s+"))
                .filter(word -> !FILLERS.contains(word.toLowerCase(Locale.ROOT)))
                .collect(Collectors.joining(" "));
        return rest.isEmpty() ? search : rest;
    }
}
