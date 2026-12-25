package com.nammakovai.admin;

import com.nammakovai.admin.AdminOverview.PopularPlace;
import com.nammakovai.admin.AdminOverview.SectionHealth;
import com.nammakovai.admin.AdminOverview.Totals;
import com.nammakovai.admin.AdminOverview.Waiting;
import com.nammakovai.category.Section;
import com.nammakovai.common.CoimbatoreTime;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lets the database do the counting: a few short queries instead of loading thousands of places. */
@Service
@PreAuthorize("hasRole('ADMIN')")
@Transactional(readOnly = true)
public class AdminOverviewService {

    private final JdbcClient jdbc;

    AdminOverviewService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public AdminOverview load() {
        return new AdminOverview(waiting(), totals(), sections(), popular("place_views"), popular("favorites"));
    }

    private Waiting waiting() {
        return jdbc.sql("""
                SELECT (SELECT count(*) FROM user_submissions WHERE status = 'PENDING') AS suggestions,
                       (SELECT min(created_at) FROM user_submissions WHERE status = 'PENDING') AS oldest,
                       (SELECT count(*) FROM places WHERE status = 'DRAFT') AS draft_places,
                       (SELECT count(*) FROM events WHERE status = 'DRAFT') AS draft_events
                """).query((row, number) -> {
                    OffsetDateTime oldest = row.getObject("oldest", OffsetDateTime.class);
                    return new Waiting(row.getLong("suggestions"), oldest == null ? null : oldest.toInstant(),
                            row.getLong("draft_places"), row.getLong("draft_events"));
                }).single();
    }

    private Totals totals() {
        return jdbc.sql("""
                SELECT (SELECT count(*) FROM places WHERE status = 'ACTIVE') AS places,
                       (SELECT count(*) FROM places WHERE status = 'ARCHIVED') AS archived_places,
                       (SELECT count(*) FROM events
                        WHERE status IN ('PUBLISHED', 'POSTPONED') AND end_date >= :today) AS upcoming_events,
                       (SELECT count(*) FROM users) AS users,
                       (SELECT count(*) FROM users WHERE created_at > now() - interval '30 days') AS new_users,
                       (SELECT count(*) FROM reviews WHERE status = 'VISIBLE') AS reviews,
                       (SELECT count(*) FROM reviews
                        WHERE status = 'VISIBLE' AND created_at > now() - interval '30 days') AS new_reviews,
                       (SELECT count(*) FROM reviews WHERE status = 'HIDDEN') AS hidden_reviews,
                       (SELECT count(*) FROM favorites) AS saves
                """).param("today", CoimbatoreTime.today()).query((row, number) -> new Totals(row.getLong("places"),
                        row.getLong("archived_places"), row.getLong("upcoming_events"), row.getLong("users"),
                        row.getLong("new_users"), row.getLong("reviews"), row.getLong("new_reviews"),
                        row.getLong("hidden_reviews"), row.getLong("saves"))).single();
    }

    /** The biggest section first. */
    private List<SectionHealth> sections() {
        return jdbc.sql("""
                SELECT c.section, count(*) AS listings,
                       count(*) FILTER (WHERE EXISTS (SELECT 1 FROM place_images i WHERE i.place_id = p.id)) AS with_photo,
                       count(p.description) AS with_details,
                       count(*) FILTER (WHERE p.verification_status <> 'NEEDS_VERIFICATION') AS checked
                FROM places p JOIN categories c ON c.id = p.category_id
                WHERE p.status = 'ACTIVE'
                GROUP BY c.section ORDER BY listings DESC, c.section
                """).query((row, number) -> new SectionHealth(Section.valueOf(row.getString("section")),
                        row.getLong("listings"), row.getLong("with_photo"), row.getLong("with_details"),
                        row.getLong("checked"))).list();
    }

    /** @param table one of our own two table names above, never text from a request */
    private List<PopularPlace> popular(String table) {
        return jdbc.sql("SELECT p.id, p.name, count(*) AS people FROM " + table + """
                 t JOIN places p ON p.id = t.place_id
                WHERE p.status = 'ACTIVE' GROUP BY p.id, p.name ORDER BY people DESC, p.name, p.id LIMIT 5
                """).query((row, number) -> new PopularPlace(row.getLong("id"), row.getString("name"),
                        row.getLong("people"))).list();
    }
}
