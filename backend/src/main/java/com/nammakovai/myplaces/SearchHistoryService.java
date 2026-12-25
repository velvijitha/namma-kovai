package com.nammakovai.myplaces;

import com.nammakovai.place.PlaceSearch;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The last searches of a logged-in user. What visitors without an account search is not stored. */
@Service
@Transactional
public class SearchHistoryService {

    static final int SHOWN = 6;

    /** Older ones are deleted, so the table cannot grow without end. */
    static final int KEPT = 30;

    private final JdbcClient jdbc;
    private final PlaceSearch search;

    public SearchHistoryService(JdbcClient jdbc, PlaceSearch search) {
        this.jdbc = jdbc;
        this.search = search;
    }

    @Transactional(readOnly = true)
    public List<String> list(Long userId) {
        return jdbc.sql("""
                SELECT query FROM search_history WHERE user_id = :userId
                GROUP BY query ORDER BY max(created_at) DESC, max(id) DESC LIMIT :shown""")
                .param("userId", userId).param("shown", SHOWN).query(String.class).list();
    }

    /** A search that is repeated moves to the top instead of being listed twice. */
    public void record(Long userId, String text) {
        String query = String.join(" ", text.strip().split("\\s+"));
        jdbc.sql("DELETE FROM search_history WHERE user_id = :userId AND query = lower(:query)")
                .param("userId", userId).param("query", query).update();
        // We count the results ourselves. A number sent by the browser could be anything.
        jdbc.sql("INSERT INTO search_history (user_id, query, result_count) VALUES (:userId, lower(:query), :results)")
                .param("userId", userId).param("query", query).param("results", search.count(query)).update();
        jdbc.sql("""
                DELETE FROM search_history WHERE user_id = :userId AND id NOT IN (
                    SELECT id FROM search_history WHERE user_id = :userId ORDER BY created_at DESC, id DESC LIMIT :kept)""")
                .param("userId", userId).param("kept", KEPT).update();
    }

    public void clear(Long userId) {
        jdbc.sql("DELETE FROM search_history WHERE user_id = :userId").param("userId", userId).update();
    }
}
