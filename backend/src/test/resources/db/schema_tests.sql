-- =============================================================================
-- NAMMA KOVAI - database schema tests
--
-- What this proves:
--   * valid rows are accepted, and defaults, the generated search column,
--     triggers and cascades behave as designed;
--   * invalid rows are rejected by the EXACT rule we expect. Each negative
--     test names the constraint that must fire, so a test cannot pass "by
--     accident" because some other rule happened to reject the row.
--
-- Everything runs in ONE transaction that is undone at the very end, so the
-- database is left exactly as it was. Sample rows use obviously fake names
-- ("Sample ...", "...@example.test"): they are not real places or people.
--
-- Run it with:  powershell -ExecutionPolicy Bypass -File scripts\test-schema.ps1
-- =============================================================================

BEGIN;

CREATE TEMP TABLE test_results (
    id    SERIAL PRIMARY KEY,
    test  TEXT NOT NULL
);

-- expect_error: runs a statement that MUST fail, and checks WHY it failed.
-- "expected" is a constraint name (e.g. 'ck_reviews_rating') or a SQLSTATE
-- error code (e.g. '23502' = a NOT NULL column was left empty).
CREATE FUNCTION pg_temp.expect_error(test_name TEXT, stmt TEXT, expected TEXT)
RETURNS void
LANGUAGE plpgsql AS $fn$
DECLARE
    got_constraint TEXT;
    got_state      TEXT;
    got_message    TEXT;
BEGIN
    BEGIN
        EXECUTE stmt;
    EXCEPTION WHEN OTHERS THEN
        GET STACKED DIAGNOSTICS
            got_constraint = CONSTRAINT_NAME,
            got_state      = RETURNED_SQLSTATE,
            got_message    = MESSAGE_TEXT;
        IF expected = got_constraint OR expected = got_state THEN
            INSERT INTO test_results (test) VALUES (test_name);
            RAISE NOTICE 'PASS  %', test_name;
            RETURN;
        END IF;
        RAISE EXCEPTION 'FAIL  % -> expected "%", got constraint "%" / SQLSTATE % / %',
            test_name, expected, got_constraint, got_state, got_message;
    END;
    RAISE EXCEPTION 'FAIL  % -> the statement was accepted, but "%" should have rejected it',
        test_name, expected;
END;
$fn$;

-- expect_true: a condition that MUST be true.
CREATE FUNCTION pg_temp.expect_true(test_name TEXT, condition BOOLEAN)
RETURNS void
LANGUAGE plpgsql AS $fn$
BEGIN
    IF condition IS NOT TRUE THEN
        RAISE EXCEPTION 'FAIL  % -> condition was %', test_name, coalesce(condition::TEXT, 'NULL');
    END IF;
    INSERT INTO test_results (test) VALUES (test_name);
    RAISE NOTICE 'PASS  %', test_name;
END;
$fn$;


-- =============================================================================
-- 1. Reference data from V2 and V3
-- =============================================================================
DO $$
BEGIN
    PERFORM pg_temp.expect_true('V2: roles CITIZEN and ADMIN exist',
        (SELECT count(*) FROM roles WHERE name IN ('CITIZEN', 'ADMIN')) = 2);
    PERFORM pg_temp.expect_true('V5: 15 destination, 14 food, 85 listing and 17 event categories',
        (SELECT count(*) FROM categories WHERE kind = 'DESTINATION') = 15
        AND (SELECT count(*) FROM categories WHERE kind = 'RESTAURANT') = 14
        AND (SELECT count(*) FROM categories WHERE kind = 'LISTING') = 85
        AND (SELECT count(*) FROM categories WHERE kind = 'EVENT') = 17);
    PERFORM pg_temp.expect_true('V3: every one of the 12 sections has categories',
        (SELECT count(DISTINCT section) FROM categories) = 12);
    PERFORM pg_temp.expect_true('V3: "shopping" became "malls" in the Shopping section',
        EXISTS (SELECT 1 FROM categories WHERE slug = 'malls' AND section = 'SHOPPING')
        AND NOT EXISTS (SELECT 1 FROM categories WHERE slug = 'shopping'));
    PERFORM pg_temp.expect_true('V3: the 24 areas of the research document exist',
        (SELECT count(*) FROM areas) = 24);
    PERFORM pg_temp.expect_true('V2: Kongu cuisine exists',
        EXISTS (SELECT 1 FROM cuisines WHERE slug = 'kongu'));
END $$;


-- =============================================================================
-- 2. Valid sample data: every statement in this section MUST succeed
-- =============================================================================

-- Dummy BCrypt-shaped hashes (60 characters). They are not real passwords.
INSERT INTO users (email, password_hash, display_name) VALUES
    ('citizen.one@example.test', '$2a$10$' || repeat('a', 53), 'Citizen One'),
    ('admin.one@example.test',   '$2a$10$' || repeat('b', 53), 'Admin One'),
    ('temp.user@example.test',   '$2a$10$' || repeat('c', 53), 'Temp User');

INSERT INTO user_roles (user_id, role_id)
SELECT u.id, r.id
FROM users u CROSS JOIN roles r
WHERE (u.email IN ('citizen.one@example.test', 'temp.user@example.test') AND r.name = 'CITIZEN')
   OR (u.email = 'admin.one@example.test');

-- A destination = a parent row in places + a child row in destinations.
INSERT INTO places (place_type, category_id, name, slug, short_description, description,
                    area, latitude, longitude, status, created_by)
VALUES ('DESTINATION',
        (SELECT id FROM categories WHERE kind = 'DESTINATION' AND slug = 'temples'),
        'Sample Hill Temple', 'sample-hill-temple',
        'Test row only - not a real place.',
        'A fictional hilltop temple used by the schema tests. Known for sunrise views.',
        'Test Area', 11.02, 76.95, 'ACTIVE',
        (SELECT id FROM users WHERE email = 'admin.one@example.test'));
-- place_type is left out on purpose, exactly as Hibernate will do it: the default fills it in.
INSERT INTO destinations (place_id, is_hidden_gem)
SELECT id, true FROM places WHERE slug = 'sample-hill-temple';

-- A restaurant with two cuisines.
INSERT INTO places (place_type, category_id, name, slug, short_description,
                    area, latitude, longitude, status)
VALUES ('RESTAURANT',
        (SELECT id FROM categories WHERE kind = 'RESTAURANT' AND slug = 'cafe'),
        'Sample Filter Coffee Cafe', 'sample-filter-coffee-cafe',
        'Test row only - not a real cafe.', 'Test Area', 11.01, 76.96, 'ACTIVE');
INSERT INTO restaurants (place_id, price_level, veg_type)
SELECT id, 2, 'PURE_VEG' FROM places WHERE slug = 'sample-filter-coffee-cafe';
INSERT INTO restaurant_cuisines (restaurant_id, cuisine_id)
SELECT p.id, c.id FROM places p CROSS JOIN cuisines c
WHERE p.slug = 'sample-filter-coffee-cafe' AND c.slug IN ('kongu', 'south-indian');

-- A street-food stall whose price level and veg type are UNKNOWN (NULL is allowed).
-- Its timestamps are set to 2020 so the updated_at trigger can be tested later.
INSERT INTO places (place_type, category_id, name, slug, short_description,
                    area, latitude, longitude, status, created_at, updated_at)
VALUES ('RESTAURANT',
        (SELECT id FROM categories WHERE kind = 'RESTAURANT' AND slug = 'street-food'),
        'Sample Street Stall', 'sample-street-stall',
        'Test row only - not a real stall.', 'Test Area', 11.00, 76.97, 'ACTIVE',
        '2020-01-01 00:00:00+00', '2020-01-01 00:00:00+00');
INSERT INTO restaurants (place_id)
SELECT id FROM places WHERE slug = 'sample-street-stall';

-- Images: one cover image and one normal image.
INSERT INTO place_images (place_id, storage_key, alt_text, credit, license, is_cover, sort_order)
SELECT id, 'test/sample-hill-temple-1.webp', 'Steps leading up to the sample hill temple',
       'Schema test', 'TEST-ONLY', true, 0
FROM places WHERE slug = 'sample-hill-temple';
INSERT INTO place_images (place_id, storage_key, alt_text, credit, license, is_cover, sort_order)
SELECT id, 'test/sample-hill-temple-2.webp', 'View from the top of the sample hill',
       'Schema test', 'TEST-ONLY', false, 1
FROM places WHERE slug = 'sample-hill-temple';

-- Opening hours: two slots on Monday (closed mid-day), an overnight slot, and 24 hours.
INSERT INTO opening_hours (place_id, day_of_week, opens_at, closes_at)
SELECT id, 1, TIME '06:00', TIME '12:00' FROM places WHERE slug = 'sample-hill-temple'
UNION ALL
SELECT id, 1, TIME '16:00', TIME '20:00' FROM places WHERE slug = 'sample-hill-temple'
UNION ALL
SELECT id, 6, TIME '18:00', TIME '01:00' FROM places WHERE slug = 'sample-filter-coffee-cafe'
UNION ALL
SELECT id, 7, TIME '00:00', TIME '00:00' FROM places WHERE slug = 'sample-street-stall';

-- Events: a checked in-person hackathon with times, and a lead that only has dates
-- (no times, organiser, mode or venue: that is allowed, we never guess them).
INSERT INTO events (category_id, title, slug, summary, organizer_name, mode, venue_name,
                    start_date, end_date, start_time, end_time, registration_url, registration_deadline,
                    status, verification_status, last_checked_at, source_url)
VALUES ((SELECT id FROM categories WHERE kind = 'EVENT' AND slug = 'hackathon'),
        'Sample Campus Hackathon', 'sample-campus-hackathon',
        'Test row only - not a real event.', 'Sample College Coding Club', 'IN_PERSON',
        'Sample College Auditorium',
        current_date + 10, current_date + 11, TIME '09:00', TIME '17:00',
        'https://example.test/register', current_date + 5,
        'PUBLISHED', 'VERIFIED', now(), 'https://example.test/sample-hackathon');
INSERT INTO events (category_id, title, slug, summary, start_date, end_date, source_url)
VALUES ((SELECT id FROM categories WHERE kind = 'EVENT' AND slug = 'workshop'),
        'Sample Online Workshop', 'sample-online-workshop',
        'Test row only - not a real event.', current_date + 20, current_date + 20,
        'https://example.test/sample-workshop');

-- V3: a place without a map pin (a research lead), and a listing (a hotel).
INSERT INTO places (place_type, category_id, name, slug, short_description, area, area_id, status, source)
VALUES ('RESTAURANT',
        (SELECT id FROM categories WHERE kind = 'RESTAURANT' AND slug = 'mess'),
        'Sample Lead Mess', 'sample-lead-mess', 'Test row only - not a real mess.',
        'Test Area and other branches', (SELECT id FROM areas WHERE slug = 'peelamedu'), 'ACTIVE',
        'Research lead');
INSERT INTO restaurants (place_id) SELECT id FROM places WHERE slug = 'sample-lead-mess';
INSERT INTO places (place_type, category_id, name, slug, short_description, scope, status, source)
VALUES ('LISTING',
        (SELECT id FROM categories WHERE kind = 'LISTING' AND slug = 'resorts'),
        'Sample Hill Resort', 'sample-hill-resort', 'Test row only - not a real resort.', 'DISTRICT', 'ACTIVE',
        'Research lead');
INSERT INTO listings (place_id) SELECT id FROM places WHERE slug = 'sample-hill-resort';

-- A review, plus the rating-counter update the review service will do in the
-- same transaction.
INSERT INTO reviews (place_id, user_id, rating, body)
VALUES ((SELECT id FROM places WHERE slug = 'sample-hill-temple'),
        (SELECT id FROM users WHERE email = 'citizen.one@example.test'),
        5, 'Test review text.');
UPDATE places SET rating_sum = rating_sum + 5, review_count = review_count + 1
WHERE slug = 'sample-hill-temple';

-- Favourites: two users each save the temple and the stall.
INSERT INTO favorites (user_id, place_id)
SELECT u.id, p.id FROM users u CROSS JOIN places p
WHERE u.email IN ('citizen.one@example.test', 'temp.user@example.test')
  AND p.slug IN ('sample-hill-temple', 'sample-street-stall');

-- Recently viewed: the same "upsert" the app will use. Run twice for one user.
INSERT INTO place_views (user_id, place_id)
SELECT u.id, p.id FROM users u CROSS JOIN places p
WHERE u.email = 'citizen.one@example.test' AND p.slug = 'sample-hill-temple'
ON CONFLICT (user_id, place_id)
DO UPDATE SET view_count = place_views.view_count + 1, last_viewed_at = now();
INSERT INTO place_views (user_id, place_id)
SELECT u.id, p.id FROM users u CROSS JOIN places p
WHERE u.email = 'citizen.one@example.test' AND p.slug = 'sample-hill-temple'
ON CONFLICT (user_id, place_id)
DO UPDATE SET view_count = place_views.view_count + 1, last_viewed_at = now();
INSERT INTO place_views (user_id, place_id)
SELECT u.id, p.id FROM users u CROSS JOIN places p
WHERE u.email = 'temp.user@example.test' AND p.slug = 'sample-hill-temple';

-- Search history: one signed-in search, one anonymous search.
INSERT INTO search_history (user_id, query, filters, result_count)
SELECT id, 'hill temple', '{"category": "temples"}', 1
FROM users WHERE email = 'temp.user@example.test';
INSERT INTO search_history (user_id, query, result_count) VALUES (NULL, 'coffee', 1);

INSERT INTO refresh_tokens (user_id, session_id, token_hash, expires_at)
SELECT id, gen_random_uuid(), repeat('ab', 32), now() + INTERVAL '7 days'
FROM users WHERE email = 'temp.user@example.test';

-- Submissions: a pending suggestion, and an approved correction.
INSERT INTO user_submissions (user_id, submission_type, payload)
SELECT id, 'NEW_RESTAURANT', '{"name": "Sample Suggested Mess", "area": "Test Area"}'
FROM users WHERE email = 'citizen.one@example.test';
INSERT INTO user_submissions (user_id, submission_type, target_place_id, payload,
                              status, reviewer_id, reviewer_note, reviewed_at)
SELECT u.id, 'PLACE_CORRECTION', p.id, '{"field": "area", "suggested": "Test Area 2"}',
       'APPROVED', a.id, 'Checked.', now()
FROM users u CROSS JOIN places p CROSS JOIN users a
WHERE u.email = 'temp.user@example.test'
  AND p.slug = 'sample-hill-temple'
  AND a.email = 'admin.one@example.test';

-- One audit entry, written by the admin.
INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id, after_state, request_id)
SELECT u.id, 'CREATE', 'PLACE', p.id,
       jsonb_build_object('name', p.name, 'status', p.status), 'test-request-1'
FROM users u CROSS JOIN places p
WHERE u.email = 'admin.one@example.test' AND p.slug = 'sample-hill-temple';


-- =============================================================================
-- 3. Behaviour checks on the valid data
-- =============================================================================
DO $$
BEGIN
    PERFORM pg_temp.expect_true('Child row gets its place_type default (Hibernate-style insert works)',
        (SELECT d.place_type FROM destinations d JOIN places p ON p.id = d.place_id
         WHERE p.slug = 'sample-hill-temple') = 'DESTINATION');
    PERFORM pg_temp.expect_true('Unknown price level and veg type are stored as NULL',
        (SELECT r.price_level IS NULL AND r.veg_type IS NULL
         FROM restaurants r JOIN places p ON p.id = r.place_id
         WHERE p.slug = 'sample-street-stall'));
    PERFORM pg_temp.expect_true('A restaurant can have several cuisines',
        (SELECT count(*) FROM restaurant_cuisines rc JOIN places p ON p.id = rc.restaurant_id
         WHERE p.slug = 'sample-filter-coffee-cafe') = 2);
    PERFORM pg_temp.expect_true('Full-text search: "hill temples" finds "Sample Hill Temple" (plural matches singular)',
        EXISTS (SELECT 1 FROM places WHERE slug = 'sample-hill-temple'
                AND search_vector @@ websearch_to_tsquery('english', 'hill temples')));
    PERFORM pg_temp.expect_true('Full-text search: words in the description are searchable ("sunrise")',
        EXISTS (SELECT 1 FROM places WHERE slug = 'sample-hill-temple'
                AND search_vector @@ websearch_to_tsquery('english', 'sunrise')));
    PERFORM pg_temp.expect_true('Full-text search: an unrelated word finds nothing ("biryani")',
        NOT EXISTS (SELECT 1 FROM places
                    WHERE search_vector @@ websearch_to_tsquery('english', 'biryani')));
    PERFORM pg_temp.expect_true('Trigram search: misspelt "Sampel Hil Temple" still matches',
        EXISTS (SELECT 1 FROM places WHERE slug = 'sample-hill-temple'
                AND name % 'Sampel Hil Temple'));
    PERFORM pg_temp.expect_true('Trigram: spelling variants "Marudamalai" / "Maruthamalai" score above 0.3',
        similarity('Marudamalai', 'Maruthamalai') > 0.3);
    PERFORM pg_temp.expect_true('Rating counters give an average of 5.0',
        (SELECT rating_sum::NUMERIC / NULLIF(review_count, 0)
         FROM places WHERE slug = 'sample-hill-temple') = 5);
    PERFORM pg_temp.expect_true('Recently-viewed upsert: two views make ONE row with view_count 2',
        (SELECT v.view_count FROM place_views v
         JOIN users u ON u.id = v.user_id JOIN places p ON p.id = v.place_id
         WHERE u.email = 'citizen.one@example.test' AND p.slug = 'sample-hill-temple') = 2);
    PERFORM pg_temp.expect_true('Opening hours: two slots on one day are allowed (mid-day closure)',
        (SELECT count(*) FROM opening_hours h JOIN places p ON p.id = h.place_id
         WHERE p.slug = 'sample-hill-temple' AND h.day_of_week = 1) = 2);
    PERFORM pg_temp.expect_true('Opening hours: overnight (18:00-01:00) and 24-hour (00:00-00:00) slots are allowed',
        (SELECT count(*) FROM opening_hours
         WHERE (opens_at = TIME '18:00' AND closes_at = TIME '01:00')
            OR (opens_at = TIME '00:00' AND closes_at = TIME '00:00')) = 2);
    PERFORM pg_temp.expect_true('Events: a lead with only dates needs no times, organiser, mode or venue',
        EXISTS (SELECT 1 FROM events WHERE slug = 'sample-online-workshop'
                AND start_time IS NULL AND organizer_name IS NULL AND mode IS NULL AND venue_name IS NULL));
    PERFORM pg_temp.expect_true('Events: new events start as drafts that need verification',
        (SELECT status = 'DRAFT' AND verification_status = 'NEEDS_VERIFICATION'
         FROM events WHERE slug = 'sample-online-workshop'));
    PERFORM pg_temp.expect_true('V3: a place without a map pin is allowed and needs verification',
        (SELECT latitude IS NULL AND verification_status = 'NEEDS_VERIFICATION' AND scope = 'CITY'
         FROM places WHERE slug = 'sample-lead-mess'));
    PERFORM pg_temp.expect_true('V3: a listing child row gets its place_type default',
        (SELECT l.place_type FROM listings l JOIN places p ON p.id = l.place_id
         WHERE p.slug = 'sample-hill-resort') = 'LISTING');
END $$;

-- The updated_at trigger: the stall was created with 2020 timestamps, so any
-- UPDATE must move updated_at to "now" and leave created_at alone.
UPDATE places SET short_description = 'Test row only - updated.' WHERE slug = 'sample-street-stall';
DO $$
BEGIN
    PERFORM pg_temp.expect_true('Trigger: an UPDATE refreshes updated_at and keeps created_at',
        (SELECT updated_at = now() AND created_at = TIMESTAMPTZ '2020-01-01 00:00:00+00'
         FROM places WHERE slug = 'sample-street-stall'));
END $$;


-- =============================================================================
-- 4. Invalid data: every statement MUST be rejected by the named rule
-- =============================================================================

-- ---- users, roles, tokens ---------------------------------------------------
DO $$
BEGIN
    PERFORM pg_temp.expect_error('users: e-mail must be stored lower-case',
        $sql$ INSERT INTO users (email, password_hash, display_name)
              VALUES ('Mixed.Case@example.test', repeat('x', 60), 'Mixed Case') $sql$,
        'ck_users_email_lowercase');
    PERFORM pg_temp.expect_error('users: e-mail must be unique',
        $sql$ INSERT INTO users (email, password_hash, display_name)
              VALUES ('citizen.one@example.test', repeat('x', 60), 'Duplicate') $sql$,
        'uq_users_email');
    PERFORM pg_temp.expect_error('users: e-mail must look like an e-mail address',
        $sql$ INSERT INTO users (email, password_hash, display_name)
              VALUES ('not-an-email', repeat('x', 60), 'No Email') $sql$,
        'ck_users_email_format');
    PERFORM pg_temp.expect_error('users: a short plain-text password is refused (only hashes fit)',
        $sql$ INSERT INTO users (email, password_hash, display_name)
              VALUES ('plain@example.test', 'password123', 'Plain Text') $sql$,
        'ck_users_password_hash');
    PERFORM pg_temp.expect_error('users: unknown status is refused',
        $sql$ UPDATE users SET status = 'BANNED' WHERE email = 'citizen.one@example.test' $sql$,
        'ck_users_status');
    PERFORM pg_temp.expect_error('users: display name is required',
        $sql$ INSERT INTO users (email, password_hash)
              VALUES ('noname@example.test', repeat('x', 60)) $sql$,
        '23502');
    PERFORM pg_temp.expect_error('user_roles: the same role cannot be granted twice',
        $sql$ INSERT INTO user_roles (user_id, role_id)
              SELECT u.id, r.id FROM users u CROSS JOIN roles r
              WHERE u.email = 'citizen.one@example.test' AND r.name = 'CITIZEN' $sql$,
        'pk_user_roles');
    PERFORM pg_temp.expect_error('user_roles: the role must exist',
        $sql$ INSERT INTO user_roles (user_id, role_id)
              SELECT id, -1 FROM users WHERE email = 'citizen.one@example.test' $sql$,
        'fk_user_roles_role');
    PERFORM pg_temp.expect_error('refresh_tokens: only a SHA-256 hex hash may be stored',
        $sql$ INSERT INTO refresh_tokens (user_id, session_id, token_hash, expires_at)
              SELECT id, gen_random_uuid(), 'raw-token-value', now() + INTERVAL '1 day'
              FROM users WHERE email = 'citizen.one@example.test' $sql$,
        'ck_refresh_tokens_hash_format');
    PERFORM pg_temp.expect_error('refresh_tokens: expiry must be after creation',
        $sql$ INSERT INTO refresh_tokens (user_id, session_id, token_hash, expires_at)
              SELECT id, gen_random_uuid(), repeat('cd', 32), now() - INTERVAL '1 day'
              FROM users WHERE email = 'citizen.one@example.test' $sql$,
        'ck_refresh_tokens_expiry');
    PERFORM pg_temp.expect_error('refresh_tokens: the same token hash cannot be stored twice',
        $sql$ INSERT INTO refresh_tokens (user_id, session_id, token_hash, expires_at)
              SELECT id, gen_random_uuid(), repeat('ab', 32), now() + INTERVAL '1 day'
              FROM users WHERE email = 'citizen.one@example.test' $sql$,
        'uq_refresh_tokens_hash');
    PERFORM pg_temp.expect_error('refresh_tokens: every token belongs to a login session',
        $sql$ INSERT INTO refresh_tokens (user_id, token_hash, expires_at)
              SELECT id, repeat('ef', 32), now() + INTERVAL '1 day'
              FROM users WHERE email = 'citizen.one@example.test' $sql$,
        '23502');
END $$;

-- ---- categories and places --------------------------------------------------
DO $$
BEGIN
    PERFORM pg_temp.expect_error('categories: kind must be DESTINATION, RESTAURANT, LISTING or EVENT',
        $sql$ INSERT INTO categories (kind, section, name, slug) VALUES ('HOTEL', 'STAYS', 'Hotels', 'hotels') $sql$,
        'ck_categories_kind');
    PERFORM pg_temp.expect_error('categories: slug must be lower-case-with-dashes',
        $sql$ INSERT INTO categories (kind, section, name, slug)
              VALUES ('DESTINATION', 'VISIT', 'Bad Slug', 'Bad Slug') $sql$,
        'ck_categories_slug');
    PERFORM pg_temp.expect_error('categories: slug is unique within a kind',
        $sql$ INSERT INTO categories (kind, section, name, slug)
              VALUES ('DESTINATION', 'VISIT', 'Temples Again', 'temples') $sql$,
        'uq_categories_kind_slug');
    PERFORM pg_temp.expect_error('categories: a category in use cannot be deleted',
        $sql$ DELETE FROM categories WHERE kind = 'DESTINATION' AND slug = 'temples' $sql$,
        'fk_places_category');
    PERFORM pg_temp.expect_error('places: a destination cannot use a restaurant category',
        $sql$ INSERT INTO places (place_type, category_id, name, slug, short_description, latitude, longitude)
              VALUES ('DESTINATION', (SELECT id FROM categories WHERE kind = 'RESTAURANT' AND slug = 'cafe'),
                      'Wrong Category', 'wrong-category', 'Test.', 11.0, 76.9) $sql$,
        'fk_places_category');
    PERFORM pg_temp.expect_error('places: swapped latitude/longitude is caught',
        $sql$ INSERT INTO places (place_type, category_id, name, slug, short_description, latitude, longitude)
              VALUES ('DESTINATION', (SELECT id FROM categories WHERE kind = 'DESTINATION' AND slug = 'temples'),
                      'Swapped Coordinates', 'swapped-coordinates', 'Test.', 76.95, 11.02) $sql$,
        'ck_places_coimbatore_region');
    PERFORM pg_temp.expect_error('places: slug must be URL-friendly',
        $sql$ INSERT INTO places (place_type, category_id, name, slug, short_description, latitude, longitude)
              VALUES ('DESTINATION', (SELECT id FROM categories WHERE kind = 'DESTINATION' AND slug = 'temples'),
                      'Bad Slug Place', 'Bad Slug!', 'Test.', 11.0, 76.9) $sql$,
        'ck_places_slug');
    PERFORM pg_temp.expect_error('places: slug must be unique',
        $sql$ INSERT INTO places (place_type, category_id, name, slug, short_description, latitude, longitude)
              VALUES ('DESTINATION', (SELECT id FROM categories WHERE kind = 'DESTINATION' AND slug = 'temples'),
                      'Another Temple', 'sample-hill-temple', 'Test.', 11.0, 76.9) $sql$,
        'uq_places_slug');
    PERFORM pg_temp.expect_error('places: name is required',
        $sql$ INSERT INTO places (place_type, category_id, slug, short_description, latitude, longitude)
              VALUES ('DESTINATION', (SELECT id FROM categories WHERE kind = 'DESTINATION' AND slug = 'temples'),
                      'no-name', 'Test.', 11.0, 76.9) $sql$,
        '23502');
    PERFORM pg_temp.expect_error('places: VERIFIED needs a source and a verification date',
        $sql$ UPDATE places SET verification_status = 'VERIFIED' WHERE slug = 'sample-hill-temple' $sql$,
        'ck_places_checked_needs_source');
    PERFORM pg_temp.expect_error('places: PLATFORM_CONFIRMED also needs the date it was seen',
        $sql$ UPDATE places SET verification_status = 'PLATFORM_CONFIRMED' WHERE slug = 'sample-lead-mess' $sql$,
        'ck_places_checked_needs_source');
    PERFORM pg_temp.expect_error('places: VERIFIED includes a checked map pin',
        $sql$ UPDATE places SET verification_status = 'VERIFIED', last_verified_at = now()
              WHERE slug = 'sample-lead-mess' $sql$,
        'ck_places_verified_needs_pin');
    PERFORM pg_temp.expect_error('places: the old UNVERIFIED value is gone',
        $sql$ UPDATE places SET verification_status = 'UNVERIFIED', last_verified_at = now()
              WHERE slug = 'sample-lead-mess' $sql$,
        'ck_places_verification_status');
    PERFORM pg_temp.expect_error('places: half a map pin is refused',
        $sql$ UPDATE places SET latitude = 11.0 WHERE slug = 'sample-lead-mess' $sql$,
        'ck_places_coordinates_pair');
    PERFORM pg_temp.expect_error('places: scope is CITY or DISTRICT',
        $sql$ UPDATE places SET scope = 'STATE' WHERE slug = 'sample-lead-mess' $sql$,
        'ck_places_scope');
    PERFORM pg_temp.expect_error('places: closure must be a known value',
        $sql$ UPDATE places SET closure = 'CLOSED_FOREVER' WHERE slug = 'sample-lead-mess' $sql$,
        'ck_places_closure');
    PERFORM pg_temp.expect_error('places: the area must exist',
        $sql$ UPDATE places SET area_id = -1 WHERE slug = 'sample-lead-mess' $sql$,
        'fk_places_area');
    PERFORM pg_temp.expect_error('places: a listing cannot use a food category',
        $sql$ UPDATE places SET category_id = (SELECT id FROM categories WHERE kind = 'RESTAURANT' AND slug = 'cafe')
              WHERE slug = 'sample-hill-resort' $sql$,
        'fk_places_category');
    PERFORM pg_temp.expect_error('categories: a hotel category cannot be put in the Food section',
        $sql$ UPDATE categories SET section = 'FOOD' WHERE kind = 'LISTING' AND slug = 'resorts' $sql$,
        'ck_categories_section');
    PERFORM pg_temp.expect_error('areas: slug must be URL-friendly',
        $sql$ INSERT INTO areas (slug, name, description) VALUES ('Bad Area!', 'Bad Area', 'Test.') $sql$,
        'ck_areas_slug');
    PERFORM pg_temp.expect_error('places: verified opening hours need a source',
        $sql$ UPDATE places SET hours_verified_at = now() WHERE slug = 'sample-hill-temple' $sql$,
        'ck_places_hours_need_source');
    PERFORM pg_temp.expect_error('places: impossible rating counters are caught (1 review cannot sum to 6)',
        $sql$ UPDATE places SET rating_sum = 6, review_count = 1
              WHERE slug = 'sample-filter-coffee-cafe' $sql$,
        'ck_places_rating_counters');
    PERFORM pg_temp.expect_error('places: unknown status is refused',
        $sql$ UPDATE places SET status = 'DELETED' WHERE slug = 'sample-hill-temple' $sql$,
        'ck_places_status');
    PERFORM pg_temp.expect_error('places: javascript: links are refused as website URLs',
        $sql$ UPDATE places SET website_url = 'javascript:alert(1)' WHERE slug = 'sample-hill-temple' $sql$,
        'ck_places_website_url');
END $$;

-- ---- destinations, restaurants, cuisines, images, hours ---------------------
DO $$
BEGIN
    PERFORM pg_temp.expect_error('destinations: a restaurant cannot also get a destination row',
        $sql$ INSERT INTO destinations (place_id)
              SELECT id FROM places WHERE slug = 'sample-filter-coffee-cafe' $sql$,
        'fk_destinations_place');
    PERFORM pg_temp.expect_error('destinations: a destination cannot silently become a restaurant',
        $sql$ UPDATE places
              SET place_type = 'RESTAURANT',
                  category_id = (SELECT id FROM categories WHERE kind = 'RESTAURANT' AND slug = 'cafe')
              WHERE slug = 'sample-hill-temple' $sql$,
        'fk_destinations_place');
    PERFORM pg_temp.expect_error('restaurants: price level is 1 to 4',
        $sql$ UPDATE restaurants SET price_level = 5
              WHERE place_id = (SELECT id FROM places WHERE slug = 'sample-filter-coffee-cafe') $sql$,
        'ck_restaurants_price_level');
    PERFORM pg_temp.expect_error('restaurants: veg type must be a known value',
        $sql$ UPDATE restaurants SET veg_type = 'VEGAN'
              WHERE place_id = (SELECT id FROM places WHERE slug = 'sample-filter-coffee-cafe') $sql$,
        'ck_restaurants_veg_type');
    PERFORM pg_temp.expect_error('restaurant_cuisines: the same cuisine cannot be linked twice',
        $sql$ INSERT INTO restaurant_cuisines (restaurant_id, cuisine_id)
              SELECT p.id, c.id FROM places p CROSS JOIN cuisines c
              WHERE p.slug = 'sample-filter-coffee-cafe' AND c.slug = 'kongu' $sql$,
        'pk_restaurant_cuisines');
    PERFORM pg_temp.expect_error('restaurant_cuisines: only restaurants can have cuisines',
        $sql$ INSERT INTO restaurant_cuisines (restaurant_id, cuisine_id)
              SELECT p.id, c.id FROM places p CROSS JOIN cuisines c
              WHERE p.slug = 'sample-hill-temple' AND c.slug = 'kongu' $sql$,
        'fk_restaurant_cuisines_restaurant');
    PERFORM pg_temp.expect_error('place_images: only one cover image per place',
        $sql$ INSERT INTO place_images (place_id, storage_key, alt_text, credit, license, is_cover)
              SELECT id, 'test/second-cover.webp', 'Another cover photo', 'Schema test', 'TEST-ONLY', true
              FROM places WHERE slug = 'sample-hill-temple' $sql$,
        'uq_place_images_one_cover');
    PERFORM pg_temp.expect_error('place_images: meaningful alt text is required (accessibility)',
        $sql$ INSERT INTO place_images (place_id, storage_key, alt_text, credit, license)
              SELECT id, 'test/no-alt.webp', '   ', 'Schema test', 'TEST-ONLY'
              FROM places WHERE slug = 'sample-hill-temple' $sql$,
        'ck_place_images_alt_text');
    PERFORM pg_temp.expect_error('opening_hours: day_of_week is 1 (Mon) to 7 (Sun)',
        $sql$ INSERT INTO opening_hours (place_id, day_of_week, opens_at, closes_at)
              SELECT id, 8, TIME '09:00', TIME '17:00' FROM places WHERE slug = 'sample-hill-temple' $sql$,
        'ck_opening_hours_day');
    PERFORM pg_temp.expect_error('opening_hours: opening = closing is only allowed as 00:00-00:00',
        $sql$ INSERT INTO opening_hours (place_id, day_of_week, opens_at, closes_at)
              SELECT id, 2, TIME '09:00', TIME '09:00' FROM places WHERE slug = 'sample-hill-temple' $sql$,
        'ck_opening_hours_times');
    PERFORM pg_temp.expect_error('opening_hours: the same slot cannot be entered twice',
        $sql$ INSERT INTO opening_hours (place_id, day_of_week, opens_at, closes_at)
              SELECT id, 1, TIME '06:00', TIME '12:00' FROM places WHERE slug = 'sample-hill-temple' $sql$,
        'uq_opening_hours_slot');
END $$;

-- ---- events -----------------------------------------------------------------
DO $$
BEGIN
    PERFORM pg_temp.expect_error('events: the end cannot be before the start',
        $sql$ INSERT INTO events (category_id, title, slug, summary, start_date, end_date, source_url)
              VALUES ((SELECT id FROM categories WHERE kind = 'EVENT' AND slug = 'workshop'),
                      'Backwards Event', 'backwards-event', 'Test.', current_date + 2, current_date + 1,
                      'https://example.test/e') $sql$,
        'ck_events_dates');
    PERFORM pg_temp.expect_error('events: an end time needs a start time',
        $sql$ UPDATE events SET end_time = TIME '18:00' WHERE slug = 'sample-online-workshop' $sql$,
        'ck_events_end_time_needs_start');
    PERFORM pg_temp.expect_error('events: on a one-day event the end time cannot be before the start time',
        $sql$ UPDATE events SET start_time = TIME '18:00', end_time = TIME '09:00'
              WHERE slug = 'sample-online-workshop' $sql$,
        'ck_events_times');
    PERFORM pg_temp.expect_error('events: a source URL is required (no unsourced events)',
        $sql$ INSERT INTO events (category_id, title, slug, summary, start_date, end_date)
              VALUES ((SELECT id FROM categories WHERE kind = 'EVENT' AND slug = 'workshop'),
                      'Unsourced Event', 'unsourced-event', 'Test.', current_date + 1, current_date + 2) $sql$,
        '23502');
    PERFORM pg_temp.expect_error('events: a checked event needs the date of the check',
        $sql$ UPDATE events SET verification_status = 'PLATFORM_CONFIRMED' WHERE slug = 'sample-online-workshop' $sql$,
        'ck_events_checked_needs_date');
    PERFORM pg_temp.expect_error('events: the registration deadline cannot be after the event ends',
        $sql$ UPDATE events SET registration_deadline = end_date + 1
              WHERE slug = 'sample-campus-hackathon' $sql$,
        'ck_events_deadline');
    PERFORM pg_temp.expect_error('events: must use an EVENT category',
        $sql$ UPDATE events
              SET category_id = (SELECT id FROM categories WHERE kind = 'DESTINATION' AND slug = 'temples')
              WHERE slug = 'sample-online-workshop' $sql$,
        'fk_events_category');
    PERFORM pg_temp.expect_error('events: mode must be a known value',
        $sql$ UPDATE events SET mode = 'SOMEWHERE' WHERE slug = 'sample-online-workshop' $sql$,
        'ck_events_mode');
    PERFORM pg_temp.expect_error('events: unknown status is refused',
        $sql$ UPDATE events SET status = 'DELETED' WHERE slug = 'sample-online-workshop' $sql$,
        'ck_events_status');
    PERFORM pg_temp.expect_error('events: javascript: links are refused',
        $sql$ UPDATE events SET registration_url = 'javascript:alert(1)' WHERE slug = 'sample-campus-hackathon' $sql$,
        'ck_events_registration_url');
END $$;

-- ---- reviews, favourites, search history ------------------------------------
DO $$
BEGIN
    PERFORM pg_temp.expect_error('reviews: rating is 1 to 5',
        $sql$ INSERT INTO reviews (place_id, user_id, rating)
              SELECT p.id, u.id, 6 FROM places p CROSS JOIN users u
              WHERE p.slug = 'sample-filter-coffee-cafe' AND u.email = 'citizen.one@example.test' $sql$,
        'ck_reviews_rating');
    PERFORM pg_temp.expect_error('reviews: one review per user per place',
        $sql$ INSERT INTO reviews (place_id, user_id, rating)
              SELECT p.id, u.id, 4 FROM places p CROSS JOIN users u
              WHERE p.slug = 'sample-hill-temple' AND u.email = 'citizen.one@example.test' $sql$,
        'uq_reviews_user_place');
    PERFORM pg_temp.expect_error('reviews: the body cannot be only spaces',
        $sql$ INSERT INTO reviews (place_id, user_id, rating, body)
              SELECT p.id, u.id, 4, '    ' FROM places p CROSS JOIN users u
              WHERE p.slug = 'sample-filter-coffee-cafe' AND u.email = 'citizen.one@example.test' $sql$,
        'ck_reviews_body');
    PERFORM pg_temp.expect_error('reviews: hiding a review needs a reason and a time',
        $sql$ UPDATE reviews SET status = 'HIDDEN' WHERE body = 'Test review text.' $sql$,
        'ck_reviews_hidden_needs_reason');
    PERFORM pg_temp.expect_error('reviews: a user who has reviews cannot be hard-deleted',
        $sql$ DELETE FROM users WHERE email = 'citizen.one@example.test' $sql$,
        'fk_reviews_user');
    PERFORM pg_temp.expect_error('favorites: a place can be saved only once per user',
        $sql$ INSERT INTO favorites (user_id, place_id)
              SELECT u.id, p.id FROM users u CROSS JOIN places p
              WHERE u.email = 'citizen.one@example.test' AND p.slug = 'sample-hill-temple' $sql$,
        'pk_favorites');
    PERFORM pg_temp.expect_error('favorites: the place must exist',
        $sql$ INSERT INTO favorites (user_id, place_id)
              SELECT id, -1 FROM users WHERE email = 'citizen.one@example.test' $sql$,
        'fk_favorites_place');
    PERFORM pg_temp.expect_error('search_history: queries are stored trimmed and lower-case',
        $sql$ INSERT INTO search_history (query, result_count) VALUES ('  Temple ', 3) $sql$,
        'ck_search_history_query');
    PERFORM pg_temp.expect_error('search_history: filters must be a JSON object',
        $sql$ INSERT INTO search_history (query, filters, result_count)
              VALUES ('temple', '[1, 2]', 3) $sql$,
        'ck_search_history_filters');
END $$;

-- ---- submissions and audit log ----------------------------------------------
DO $$
BEGIN
    PERFORM pg_temp.expect_error('user_submissions: a place correction must name the place',
        $sql$ INSERT INTO user_submissions (user_id, submission_type, payload)
              SELECT id, 'PLACE_CORRECTION', '{"field": "area"}'
              FROM users WHERE email = 'citizen.one@example.test' $sql$,
        'ck_user_submissions_target');
    PERFORM pg_temp.expect_error('user_submissions: a new-restaurant suggestion cannot point at an existing place',
        $sql$ INSERT INTO user_submissions (user_id, submission_type, target_place_id, payload)
              SELECT u.id, 'NEW_RESTAURANT', p.id, '{"name": "X"}'
              FROM users u CROSS JOIN places p
              WHERE u.email = 'citizen.one@example.test' AND p.slug = 'sample-hill-temple' $sql$,
        'ck_user_submissions_target');
    PERFORM pg_temp.expect_error('user_submissions: a PENDING item cannot have a review time',
        $sql$ UPDATE user_submissions SET reviewed_at = now() WHERE status = 'PENDING' $sql$,
        'ck_user_submissions_review_state');
    PERFORM pg_temp.expect_error('user_submissions: APPROVED needs a review time',
        $sql$ UPDATE user_submissions SET status = 'APPROVED' WHERE status = 'PENDING' $sql$,
        'ck_user_submissions_review_state');
    PERFORM pg_temp.expect_error('user_submissions: the payload must be a JSON object',
        $sql$ INSERT INTO user_submissions (user_id, submission_type, payload)
              SELECT id, 'NEW_EVENT', '"just a string"'
              FROM users WHERE email = 'citizen.one@example.test' $sql$,
        'ck_user_submissions_payload');
    PERFORM pg_temp.expect_error('audit_logs: entries cannot be edited (append-only)',
        $sql$ UPDATE audit_logs SET action = 'DELETE' WHERE request_id = 'test-request-1' $sql$,
        'audit_logs_append_only');
    PERFORM pg_temp.expect_error('audit_logs: entries cannot be deleted (append-only)',
        $sql$ DELETE FROM audit_logs WHERE request_id = 'test-request-1' $sql$,
        'audit_logs_append_only');
    PERFORM pg_temp.expect_error('audit_logs: TRUNCATE is blocked too',
        $sql$ TRUNCATE audit_logs $sql$,
        'audit_logs_append_only');
    PERFORM pg_temp.expect_error('audit_logs: an entry must record a before or after state',
        $sql$ INSERT INTO audit_logs (action, entity_type, entity_id)
              VALUES ('UPDATE', 'PLACE', 1) $sql$,
        'ck_audit_logs_has_state');
    PERFORM pg_temp.expect_error('audit_logs: the action must be a known value',
        $sql$ INSERT INTO audit_logs (action, entity_type, entity_id, after_state)
              VALUES ('HACK', 'PLACE', 1, '{}') $sql$,
        'ck_audit_logs_action');
    PERFORM pg_temp.expect_error('audit_logs: an admin who made changes cannot be hard-deleted',
        $sql$ DELETE FROM users WHERE email = 'admin.one@example.test' $sql$,
        'fk_audit_logs_actor');
END $$;


-- =============================================================================
-- 5. Cascades: deleting a parent row removes the rows that depend on it
-- =============================================================================
-- Remember the ids before deleting, so we can look for leftovers afterwards.
CREATE TEMP TABLE deleted_user  AS SELECT id FROM users  WHERE email = 'temp.user@example.test';
CREATE TEMP TABLE deleted_place AS SELECT id FROM places WHERE slug  = 'sample-street-stall';

-- temp.user has a role, favourites, a view, a search, a token and a submission,
-- but no reviews and no audit entries, so it may be deleted.
DELETE FROM users WHERE id = (SELECT id FROM deleted_user);
-- The stall has a restaurants row, opening hours and a favourite.
DELETE FROM places WHERE id = (SELECT id FROM deleted_place);

DO $$
BEGIN
    PERFORM pg_temp.expect_true('Cascade: deleting a user removes their roles, favourites, views, searches, tokens and submissions',
        NOT EXISTS (SELECT 1 FROM user_roles       WHERE user_id IN (SELECT id FROM deleted_user))
        AND NOT EXISTS (SELECT 1 FROM favorites        WHERE user_id IN (SELECT id FROM deleted_user))
        AND NOT EXISTS (SELECT 1 FROM place_views      WHERE user_id IN (SELECT id FROM deleted_user))
        AND NOT EXISTS (SELECT 1 FROM search_history   WHERE user_id IN (SELECT id FROM deleted_user))
        AND NOT EXISTS (SELECT 1 FROM refresh_tokens   WHERE user_id IN (SELECT id FROM deleted_user))
        AND NOT EXISTS (SELECT 1 FROM user_submissions WHERE user_id IN (SELECT id FROM deleted_user)));
    PERFORM pg_temp.expect_true('Cascade: anonymous searches are kept (they belong to no user)',
        (SELECT count(*) FROM search_history WHERE user_id IS NULL) = 1);
    PERFORM pg_temp.expect_true('Cascade: deleting a place removes its restaurant row, opening hours and favourites',
        NOT EXISTS (SELECT 1 FROM restaurants   WHERE place_id IN (SELECT id FROM deleted_place))
        AND NOT EXISTS (SELECT 1 FROM opening_hours WHERE place_id IN (SELECT id FROM deleted_place))
        AND NOT EXISTS (SELECT 1 FROM favorites     WHERE place_id IN (SELECT id FROM deleted_place)));
    PERFORM pg_temp.expect_true('Cascade: other users and places are untouched',
        (SELECT count(*) FROM users) = 2 AND (SELECT count(*) FROM places) = 4);
END $$;


-- =============================================================================
-- Summary. Reaching this point means every check above passed (any failure
-- stops the script immediately with a FAIL message).
-- =============================================================================
DO $$
DECLARE
    passed INTEGER;
BEGIN
    SELECT count(*) INTO passed FROM test_results;
    RAISE NOTICE '=== ALL % SCHEMA CHECKS PASSED ===', passed;
END $$;

ROLLBACK;
