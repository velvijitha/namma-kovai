package com.nammakovai.place;

import com.nammakovai.common.SearchWords;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.place.dto.PlaceQuery;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Finds the IDs of places: search, filters and order in one query. It is plain SQL, because it
 * uses things JPA has no words for, such as the text indexes of PostgreSQL.
 *
 * The query is put together from the pieces below. What a visitor typed is never part of the SQL
 * text; it only travels as a parameter (":area"). That is what stops SQL injection.
 */
@Repository
public class PlaceSearch {

    /**
     * Every word of the search must be found, but each may be found somewhere else: "biryani" as
     * the cuisine and "peelamedu" as the area. "hits" collects for each word the places that have
     * it, "found" keeps those that have all of them. Words that are only in the long description
     * count too, but such a place comes after the others (tier 2).
     */
    private static final String FOUND = """
            WITH words AS MATERIALIZED (
                SELECT DISTINCT word, search_pattern(word) AS pattern
                FROM string_to_table(search_text(:words), ' ') AS word WHERE word <> ''
            ), hits AS (
                SELECT p.id, w.word, 1 AS tier
                FROM words w JOIN places p ON p.search_words LIKE w.pattern
                UNION ALL
                SELECT p.id, w.word, 1
                FROM words w JOIN categories c ON ' ' || search_text(c.name) LIKE w.pattern
                             JOIN places p ON p.category_id = c.id
                UNION ALL
                SELECT p.id, w.word, 1
                FROM words w JOIN areas a ON ' ' || search_text(a.name) LIKE w.pattern
                             JOIN places p ON p.area_id = a.id
                UNION ALL
                SELECT rc.restaurant_id, w.word, 1
                FROM words w JOIN cuisines c ON ' ' || search_text(c.name) LIKE w.pattern
                             JOIN restaurant_cuisines rc ON rc.cuisine_id = c.id
                UNION ALL
                SELECT p.id, w.word, 2
                FROM words w JOIN places p ON p.search_vector @@ plainto_tsquery('english', w.word)
            ), found AS (
                SELECT id, max(tier) AS tier
                FROM (SELECT id, word, min(tier) AS tier FROM hits GROUP BY id, word) AS best
                GROUP BY id HAVING count(*) = (SELECT count(*) FROM words)
            )
            """;

    private static final String PHOTOS_FIRST =
            "EXISTS (SELECT 1 FROM place_images i WHERE i.place_id = p.id) DESC, p.name, p.id";

    /** The name is exactly the search, or starts with it, or has the most of its words. */
    private static final String BEST_MATCH = """
            found.tier,
            CASE WHEN tidy.name = tidy.search THEN 0 WHEN starts_with(tidy.name, tidy.search) THEN 1 ELSE 2 END,
            (SELECT count(*) FROM words w WHERE tidy.name LIKE w.pattern) DESC,
            """ + PHOTOS_FIRST;

    /**
     * One review with 5 stars says less than forty with 4.8. So every place starts with five
     * imagined reviews of 3.5 stars, which stop mattering as real ones come in.
     */
    private static final String BEST_RATED =
            "p.review_count = 0, (p.rating_sum + 5 * 3.5) / (p.review_count + 5) DESC, p.review_count DESC, p.name, p.id";

    /** Kilometres along the surface of the earth from the given point (the "haversine" formula). */
    private static final String DISTANCE = """
            (2 * 6371 * asin(least(1, sqrt(power(sin(radians(p.latitude - :lat) / 2), 2)
                + cos(radians(:lat)) * cos(radians(p.latitude)) * power(sin(radians(p.longitude - :lng) / 2), 2)))))""";

    private final JdbcClient jdbc;

    public PlaceSearch(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** @param ids only those of the asked page, in order */
    public record Result(List<Long> ids, long total) {
    }

    private record Row(long id, long total) {
    }

    /** @param type only this kind of place, or null for all */
    public Result find(PlaceType type, PlaceQuery query, PageParams page) {
        Map<String, Object> values = new HashMap<>();
        String from = from(type, query, values);
        values.put("size", page.size());
        values.put("offset", (long) page.page() * page.size());

        // "count(*) OVER ()" adds the number of all matches to every row, which saves a second query.
        List<Row> rows = jdbc.sql((query.q() == null ? "" : FOUND) + "SELECT p.id, count(*) OVER () AS total "
                        + from + " ORDER BY " + order(query) + " LIMIT :size OFFSET :offset")
                .params(values)
                .query((row, number) -> new Row(row.getLong("id"), row.getLong("total"))).list();
        // A page after the last one has no rows that could tell the total.
        long total = !rows.isEmpty() ? rows.getFirst().total() : page.page() == 0 ? 0 : count(query, from, values);
        return new Result(rows.stream().map(Row::id).toList(), total);
    }

    /** How many places a search finds. */
    public long count(String search) {
        Map<String, Object> values = new HashMap<>();
        PlaceQuery query = PlaceQuery.simple(null, null, search);
        return count(query, from(null, query, values), values);
    }

    private long count(PlaceQuery query, String from, Map<String, Object> values) {
        return jdbc.sql((query.q() == null ? "" : FOUND) + "SELECT count(*) " + from)
                .params(values).query(Long.class).single();
    }

    /** Builds "FROM ... WHERE ..." with only the filters that were given, and adds their values. */
    private static String from(PlaceType type, PlaceQuery query, Map<String, Object> values) {
        List<String> conditions = new ArrayList<>(List.of("p.status = 'ACTIVE'"));
        String tables = "FROM places p JOIN categories c ON c.id = p.category_id";
        if (query.q() != null) {
            tables += """
                     JOIN found ON found.id = p.id
                    CROSS JOIN LATERAL (SELECT ' ' || search_text(p.name) AS name,
                                               ' ' || search_text(:search) AS search) AS tidy""";
            values.put("words", SearchWords.withoutFillers(query.q()));
            values.put("search", query.q());
        }
        if (type != null) {
            conditions.add("p.place_type = :type");
            values.put("type", type.name());
        }
        if (query.section() != null) {
            conditions.add("c.section = :section");
            values.put("section", query.section().name());
        }
        if (query.category() != null) {
            conditions.add("c.slug = :category");
            values.put("category", query.category());
        }
        if (query.area() != null) {
            conditions.add("p.area_id = (SELECT id FROM areas WHERE slug = :area)");
            values.put("area", query.area());
        }
        if (query.scope() != null) {
            conditions.add("p.scope = :scope");
            values.put("scope", query.scope().name());
        }
        if (query.hiddenGem() != null) {
            conditions.add("EXISTS (SELECT 1 FROM destinations d WHERE d.place_id = p.id AND d.is_hidden_gem = :hiddenGem)");
            values.put("hiddenGem", query.hiddenGem());
        }
        if (query.veg() != null) {
            conditions.add("EXISTS (SELECT 1 FROM restaurants r WHERE r.place_id = p.id AND r.veg_type = :veg)");
            values.put("veg", query.veg().name());
        }
        if (query.maxPrice() != null) {
            conditions.add("EXISTS (SELECT 1 FROM restaurants r WHERE r.place_id = p.id AND r.price_level <= :maxPrice)");
            values.put("maxPrice", query.maxPrice());
        }
        if (query.cuisine() != null) {
            conditions.add("""
                    EXISTS (SELECT 1 FROM restaurant_cuisines rc JOIN cuisines cu ON cu.id = rc.cuisine_id
                            WHERE rc.restaurant_id = p.id AND cu.slug = :cuisine)""");
            values.put("cuisine", query.cuisine());
        }
        if (query.minRating() != null) {
            conditions.add("p.review_count > 0 AND p.rating_sum >= :minRating * p.review_count");
            values.put("minRating", query.minRating());
        }
        if (query.lat() != null) {
            conditions.add("p.latitude IS NOT NULL");
            values.put("lat", query.lat());
            values.put("lng", query.lng());
        }
        if (query.within() != null) {
            // First a square around the point, which the index on latitude and longitude finds fast;
            // then the exact distance, which cuts off the corners. One degree is about 111 km.
            conditions.add("p.latitude BETWEEN :lat - :degrees AND :lat + :degrees");
            conditions.add("p.longitude BETWEEN :lng - :degrees / cos(radians(:lat)) AND :lng + :degrees / cos(radians(:lat))");
            conditions.add(DISTANCE + " <= :within");
            values.put("degrees", query.within() / 110);
            values.put("within", query.within());
        }
        return tables + " WHERE " + String.join(" AND ", conditions);
    }

    /** Always ends with the ID: two places may share a name, and without it one could appear on two pages. */
    private static String order(PlaceQuery query) {
        return switch (query.sort()) {
            case SUGGESTED -> query.q() == null ? PHOTOS_FIRST : BEST_MATCH;
            case NAME -> "p.name, p.id";
            case NEWEST -> "p.created_at DESC, p.id DESC";
            case RATING -> BEST_RATED;
            case NEAREST -> DISTANCE + ", p.name, p.id";
        };
    }

    /**
     * Corrects typing mistakes with the words we know: "anapoorna" becomes "annapoorna". A word is
     * only replaced by one that is much more common here, with at most two letters different (one in
     * a short word). Between several, the common ones and the most similar ones win.
     *
     * @return empty when nothing needs correcting, or when we have no idea for one of the words
     */
    public Optional<String> correct(String search) {
        List<Correction> words = jdbc.sql("""
                WITH names AS (
                    SELECT search_words AS words, 1 AS uses FROM places WHERE status = 'ACTIVE'
                    UNION ALL
                    SELECT search_text(c.name), count(*)
                    FROM categories c JOIN places p ON p.category_id = c.id GROUP BY c.id
                    UNION ALL
                    SELECT search_text(a.name), count(*) FROM areas a JOIN places p ON p.area_id = a.id GROUP BY a.id
                    UNION ALL
                    SELECT search_text(c.name), count(*)
                    FROM cuisines c JOIN restaurant_cuisines rc ON rc.cuisine_id = c.id GROUP BY c.id
                ), vocabulary AS MATERIALIZED (
                    SELECT word, sum(uses) AS uses FROM names, string_to_table(words, ' ') AS word
                    WHERE char_length(word) BETWEEN 1 AND 60 GROUP BY word
                ), typed AS MATERIALIZED (
                    SELECT t.word, t.position,
                           coalesce((SELECT sum(v.uses) FROM vocabulary v
                                     WHERE ' ' || v.word LIKE search_pattern(t.word)), 0) AS uses
                    FROM string_to_table(search_text(:search), ' ') WITH ORDINALITY AS t(word, position)
                    WHERE t.word <> ''
                )
                SELECT t.word, t.uses, better.word AS better
                FROM typed t LEFT JOIN LATERAL (
                    SELECT v.word FROM vocabulary v
                    WHERE char_length(t.word) >= 4 AND v.uses > 10 * t.uses
                      AND char_length(v.word) BETWEEN char_length(t.word) - 2 AND char_length(t.word) + 2
                      AND levenshtein_less_equal(v.word, t.word, 2)
                          <= CASE WHEN char_length(t.word) >= 6 THEN 2 ELSE 1 END
                    ORDER BY v.uses / power(4, levenshtein_less_equal(v.word, t.word, 2)) DESC, v.word
                    LIMIT 1) AS better ON true
                ORDER BY t.position""")
                .param("search", SearchWords.withoutFillers(search))
                .query(Correction.class).list();
        boolean corrected = words.stream().anyMatch(word -> word.better() != null);
        boolean noIdea = words.stream().anyMatch(word -> word.better() == null && word.uses() == 0);
        return corrected && !noIdea
                ? Optional.of(String.join(" ", words.stream().map(Correction::best).toList()))
                : Optional.empty();
    }

    /** @param uses how often places here have the typed word */
    private record Correction(String word, long uses, String better) {

        String best() {
            return better == null ? word : better;
        }
    }
}
