package com.nammakovai.myplaces;

import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.place.PlaceCards;
import com.nammakovai.place.dto.PlaceCard;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Picked for you". It compares places by what they are ("content-based"): somebody who saves
 * biryani places in Peelamedu probably likes another one. It needs no other users, so it already
 * works on a new website, and every pick can say why it was picked.
 *
 * 1. interest: points for each place this user showed interest in. Saving it or a good review
 *    counts most, opening it a little. A bad review takes points away.
 * 2. liked_...: what share of all points went to each category, cuisine and area.
 * 3. scored: every place they have not seen yet gets points for what it has in common with that.
 * 4. The last part keeps the list mixed: one branch per chain, and a small minus for the second,
 *    third ... place of the same category.
 *
 * Hospitals, banks and bus stops are left out, both as a sign of interest and as a pick. Nobody
 * wants to be reminded of the clinic they looked up last week. Bars are only picked for people who
 * liked a bar, not for everybody who likes the same food.
 */
@Service
@Transactional(readOnly = true)
public class RecommendationService {

    static final int LIMIT = 8;

    /** With fewer places than this we would only be guessing. */
    static final int NEEDED = 3;

    private static final String PICKS = """
            WITH interest AS (
                SELECT place_id, sum(points) AS points FROM (
                    SELECT place_id, 3.0 AS points FROM favorites WHERE user_id = :userId
                    UNION ALL
                    (SELECT place_id, least(view_count, 4) * 0.5 FROM place_views WHERE user_id = :userId
                     ORDER BY last_viewed_at DESC LIMIT 50)
                    UNION ALL
                    SELECT place_id, CASE WHEN rating >= 4 THEN 3.0 WHEN rating <= 2 THEN -5.0 ELSE 0 END
                    FROM reviews WHERE user_id = :userId
                ) AS signal GROUP BY place_id
            ), liked AS (
                SELECT p.id, p.category_id, p.area_id, i.points
                FROM interest i JOIN places p ON p.id = i.place_id JOIN categories c ON c.id = p.category_id
                WHERE i.points > 0 AND c.section NOT IN ('HEALTH', 'SERVICES', 'TRANSPORT')
            ), everything AS (
                SELECT sum(points) AS points FROM liked HAVING count(*) >= :needed
            ), liked_categories AS (
                SELECT l.category_id, sum(l.points) / max(e.points) AS share
                FROM liked l CROSS JOIN everything e GROUP BY l.category_id
            ), liked_areas AS (
                SELECT l.area_id, sum(l.points) / max(e.points) AS share
                FROM liked l CROSS JOIN everything e WHERE l.area_id IS NOT NULL GROUP BY l.area_id
            ), liked_cuisines AS (
                SELECT rc.cuisine_id, sum(l.points) / max(e.points) AS share
                FROM liked l CROSS JOIN everything e JOIN restaurant_cuisines rc ON rc.restaurant_id = l.id
                GROUP BY rc.cuisine_id
            ), scored AS (
                SELECT p.id, p.name, p.category_id,
                       CASE WHEN coalesce(cuisine.share, 0) >= coalesce(lc.share, 0) THEN cuisine.name ELSE c.name END AS what,
                       a.name AS area,
                       round(3 * coalesce(lc.share, 0) + 3 * coalesce(cuisine.share, 0) + 2 * coalesce(la.share, 0)
                             + CASE WHEN EXISTS (SELECT 1 FROM place_images i WHERE i.place_id = p.id) THEN 0.3 ELSE 0 END
                             + CASE WHEN p.verification_status = 'VERIFIED' THEN 0.3 ELSE 0 END
                             + CASE WHEN p.review_count > 0
                                    THEN 0.4 * ((p.rating_sum + 5 * 3.5) / (p.review_count + 5) - 3.5) ELSE 0 END, 1) AS score
                FROM places p
                JOIN categories c ON c.id = p.category_id
                LEFT JOIN liked_categories lc ON lc.category_id = p.category_id
                LEFT JOIN liked_areas la ON la.area_id = p.area_id
                LEFT JOIN areas a ON a.id = la.area_id
                LEFT JOIN LATERAL (
                    SELECT cu.name, l.share FROM restaurant_cuisines rc
                    JOIN liked_cuisines l ON l.cuisine_id = rc.cuisine_id JOIN cuisines cu ON cu.id = rc.cuisine_id
                    WHERE rc.restaurant_id = p.id ORDER BY l.share DESC, cu.name LIMIT 1) AS cuisine ON true
                WHERE p.status = 'ACTIVE' AND p.closure IS NULL
                  AND c.section NOT IN ('HEALTH', 'SERVICES', 'TRANSPORT')
                  AND (lc.share IS NOT NULL OR (cuisine.share IS NOT NULL AND c.slug <> 'restobar'))
                  AND NOT EXISTS (SELECT 1 FROM interest i JOIN places seen ON seen.id = i.place_id
                                  WHERE seen.id = p.id OR seen.name = p.name)
            ), numbered AS (
                SELECT *, md5(id || :today) AS mixed,
                       row_number() OVER (PARTITION BY name ORDER BY score DESC, id) AS branch,
                       row_number() OVER (PARTITION BY category_id ORDER BY score DESC, md5(id || :today)) AS place_in_category
                FROM scored
            )
            SELECT id, what, area FROM numbered
            WHERE branch = 1
            ORDER BY score - 0.2 * (place_in_category - 1) DESC, mixed
            LIMIT :limit
            """;

    private final JdbcClient jdbc;
    private final PlaceCards cards;

    public RecommendationService(JdbcClient jdbc, PlaceCards cards) {
        this.jdbc = jdbc;
        this.cards = cards;
    }

    private record Pick(long id, String what, String area) {
    }

    /**
     * Places with the same score are mixed by the date, so every day brings other ones, but the
     * list does not jump around each time the page is opened.
     */
    public List<Recommendation> list(Long userId) {
        List<Pick> picks = jdbc.sql(PICKS)
                .param("userId", userId).param("needed", NEEDED).param("limit", LIMIT)
                .param("today", CoimbatoreTime.today().toString())
                .query(Pick.class).list();
        Map<Long, PlaceCard> places = cards.inOrder(picks.stream().map(Pick::id).toList()).stream()
                .collect(Collectors.toMap(PlaceCard::id, Function.identity()));
        List<Recommendation> list = new ArrayList<>();
        for (Pick pick : picks) {
            PlaceCard place = places.get(pick.id());
            if (place != null) {
                list.add(new Recommendation(place,
                        pick.area() == null ? List.of(pick.what()) : List.of(pick.what(), pick.area())));
            }
        }
        return list;
    }
}
