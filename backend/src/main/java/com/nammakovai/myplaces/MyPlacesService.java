package com.nammakovai.myplaces;

import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.place.PlaceCards;
import com.nammakovai.place.PlaceRepository;
import com.nammakovai.place.PlaceStatus;
import com.nammakovai.place.dto.PlaceCard;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Saved and recently viewed places. Both tables only link a user to a place, so this uses plain
 * SQL: "ON CONFLICT" lets the database handle two clicks at the same moment, which JPA cannot.
 */
@Service
@Transactional
public class MyPlacesService {

    // An archived place is hidden everywhere, so also here. Its row stays: when an admin
    // restores the place, it is back in the list.
    private static final String FAVOURITES = """
            FROM favorites mine JOIN places p ON p.id = mine.place_id
            WHERE mine.user_id = :userId AND p.status = 'ACTIVE'
            """;
    private static final String VIEWS = """
            FROM place_views mine JOIN places p ON p.id = mine.place_id
            WHERE mine.user_id = :userId AND p.status = 'ACTIVE'
            """;

    private final JdbcClient jdbc;
    private final PlaceRepository places;
    private final PlaceCards cards;

    public MyPlacesService(JdbcClient jdbc, PlaceRepository places, PlaceCards cards) {
        this.jdbc = jdbc;
        this.places = places;
        this.cards = cards;
    }

    @Transactional(readOnly = true)
    public PageResponse<PlaceCard> listFavourites(Long userId, PageParams page) {
        return list(FAVOURITES, "mine.created_at", userId, page);
    }

    @Transactional(readOnly = true)
    public List<Long> listFavouriteIds(Long userId) {
        return jdbc.sql("SELECT mine.place_id " + FAVOURITES + "ORDER BY mine.place_id")
                .param("userId", userId).query(Long.class).list();
    }

    /** DO NOTHING keeps the first date, so saving a place again does not move it to the top. */
    public void addFavourite(Long userId, Long placeId) {
        checkPublic(placeId);
        jdbc.sql("INSERT INTO favorites (user_id, place_id) VALUES (:userId, :placeId) ON CONFLICT DO NOTHING")
                .param("userId", userId).param("placeId", placeId).update();
    }

    /** No error when it was not saved: the user wanted it gone, and it is gone. */
    public void removeFavourite(Long userId, Long placeId) {
        jdbc.sql("DELETE FROM favorites WHERE user_id = :userId AND place_id = :placeId")
                .param("userId", userId).param("placeId", placeId).update();
    }

    @Transactional(readOnly = true)
    public PageResponse<PlaceCard> listRecentlyViewed(Long userId, PageParams page) {
        return list(VIEWS, "mine.last_viewed_at", userId, page);
    }

    /**
     * One row per user and place. now() is the start of the transaction, so of two requests the
     * later one to write may carry the earlier time. GREATEST makes sure the time never goes back.
     */
    public void recordView(Long userId, Long placeId) {
        checkPublic(placeId);
        jdbc.sql("""
                INSERT INTO place_views (user_id, place_id) VALUES (:userId, :placeId)
                ON CONFLICT (user_id, place_id) DO UPDATE
                SET view_count = place_views.view_count + 1,
                    last_viewed_at = GREATEST(place_views.last_viewed_at, excluded.last_viewed_at)
                """)
                .param("userId", userId).param("placeId", placeId).update();
    }

    public void clearRecentlyViewed(Long userId) {
        jdbc.sql("DELETE FROM place_views WHERE user_id = :userId").param("userId", userId).update();
    }

    /**
     * First the IDs of this page in the right order, then the places themselves in one query.
     *
     * @param from       one of the two constants above, never text from a request
     * @param timeColumn newest first
     */
    private PageResponse<PlaceCard> list(String from, String timeColumn, Long userId, PageParams page) {
        long total = jdbc.sql("SELECT count(*) " + from).param("userId", userId).query(Long.class).single();
        List<Long> ids = jdbc.sql("SELECT mine.place_id " + from + "ORDER BY " + timeColumn
                        + " DESC, mine.place_id DESC LIMIT :size OFFSET :offset")
                .param("userId", userId).param("size", page.size()).param("offset", (long) page.page() * page.size())
                .query(Long.class).list();
        return PageResponse.of(cards.inOrder(ids), page, total);
    }

    private void checkPublic(Long placeId) {
        if (!places.existsByIdAndStatus(placeId, PlaceStatus.ACTIVE)) {
            throw new ResourceNotFoundException("This place does not exist.");
        }
    }
}
