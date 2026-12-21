package com.nammakovai.place;

import com.nammakovai.common.exception.InvalidFieldException;
import java.text.Normalizer;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** Makes web address parts: "Café Coffee & Co." becomes "cafe-coffee-co". */
@Component
public class Slugs {

    private static final int MAX_LENGTH = 130; // leaves room for "-2" at the end

    private final PlaceRepository places;

    Slugs(PlaceRepository places) {
        this.places = places;
    }

    /** Branches often share a name, so a taken slug gets a number: annapoorna, annapoorna-2, ... */
    String createFrom(String name) {
        String base = simplify(name);
        if (base.isEmpty()) {
            // A name in Tamil letters has nothing we can turn into a-z by rule.
            throw new InvalidFieldException("slug", "is needed, because the name has no English letters or digits");
        }
        String slug = base;
        for (int number = 2; places.existsBySlug(slug); number++) {
            slug = base + "-" + number;
        }
        return slug;
    }

    /** Only the rule, without checking which slugs are taken. */
    public static String simplify(String name) {
        String plain = Normalizer.normalize(name, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "")           // accents: é becomes e
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-");
        String shortened = plain.substring(0, Math.min(plain.length(), MAX_LENGTH));
        return shortened.replaceAll("^-+|-+$", "");
    }
}
