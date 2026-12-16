-- =============================================================================
-- NAMMA KOVAI - V1: initial database schema
--
-- Flyway runs this file exactly once, inside a transaction (Phase 3 onwards).
-- NEVER edit this file after it has been applied anywhere. Schema changes go
-- into a NEW file: V3__..., V4__..., and so on.
--
-- Naming convention (the backend maps these names to friendly API errors):
--   pk_<table>           primary key
--   fk_<table>_<what>    foreign key
--   uq_<table>_<what>    unique constraint or unique index
--   ck_<table>_<what>    check constraint
--   ix_<table>_<what>    ordinary index
--
-- Column types are chosen to map cleanly to Java (Hibernate):
--   BIGINT -> Long, INTEGER -> Integer, DOUBLE PRECISION -> Double,
--   VARCHAR -> String, BOOLEAN -> Boolean, TIMESTAMPTZ -> Instant,
--   TIME -> LocalTime, JSONB -> String/Map (with @JdbcTypeCode(SqlTypes.JSON)).
-- All timestamps are TIMESTAMPTZ: stored in UTC, shown in IST by the frontend.
-- =============================================================================

-- Trigram matching, for typo-tolerant search: "Maruthamalai" still finds
-- "Marudamalai". pg_trgm is a "trusted" extension, so the database owner can
-- enable it without being a superuser.
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- -----------------------------------------------------------------------------
-- Shared trigger function: keeps updated_at correct on EVERY update, no matter
-- who runs it (the Spring app, an admin in psql, a later migration).
-- -----------------------------------------------------------------------------
CREATE FUNCTION set_updated_at() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at := now();
    RETURN NEW;
END;
$$;


-- =============================================================================
-- 1. IDENTITY: users, roles, user_roles, refresh_tokens
-- =============================================================================

CREATE TABLE users (
    id             BIGINT       GENERATED ALWAYS AS IDENTITY,
    email          VARCHAR(254) NOT NULL,
    password_hash  VARCHAR(100) NOT NULL,
    display_name   VARCHAR(60)  NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    last_login_at  TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_users PRIMARY KEY (id),
    -- The app stores e-mails lower-case, so a plain UNIQUE also blocks
    -- "Asha@x.com" vs "asha@x.com" duplicates.
    CONSTRAINT uq_users_email UNIQUE (email),
    CONSTRAINT ck_users_email_lowercase CHECK (email = lower(email)),
    CONSTRAINT ck_users_email_format
        CHECK (email ~ '^[^@[:space:]]+@[^@[:space:]]+\.[^@[:space:]]+$'),
    -- Safety net: a BCrypt hash is 60 characters. A short value here means a
    -- bug tried to store a plain-text password.
    CONSTRAINT ck_users_password_hash CHECK (char_length(password_hash) >= 50),
    CONSTRAINT ck_users_display_name CHECK (char_length(btrim(display_name)) >= 2),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED'))
);

CREATE TABLE roles (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY,
    name        VARCHAR(30) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_roles PRIMARY KEY (id),
    CONSTRAINT uq_roles_name UNIQUE (name),
    CONSTRAINT ck_roles_name CHECK (name ~ '^[A-Z][A-Z_]*$')
);

-- Many-to-many link: one user can hold several roles (an admin is also a citizen).
CREATE TABLE user_roles (
    user_id     BIGINT      NOT NULL,
    role_id     BIGINT      NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_user_roles PRIMARY KEY (user_id, role_id),
    CONSTRAINT fk_user_roles_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_roles_role FOREIGN KEY (role_id)
        REFERENCES roles (id) ON DELETE RESTRICT
);
-- The primary key already indexes (user_id, ...). This one serves "who has role X".
CREATE INDEX ix_user_roles_role ON user_roles (role_id);

-- Refresh tokens (Phase 4). Only a SHA-256 hash is stored, never the token
-- itself, so a database leak does not hand out working sessions.
CREATE TABLE refresh_tokens (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY,
    user_id     BIGINT      NOT NULL,
    token_hash  VARCHAR(64) NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    revoked_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_refresh_tokens PRIMARY KEY (id),
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_refresh_tokens_hash_format CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_refresh_tokens_expiry CHECK (expires_at > created_at)
);
CREATE INDEX ix_refresh_tokens_user ON refresh_tokens (user_id);


-- =============================================================================
-- 2. CONTENT: categories, places (+ destinations, restaurants), cuisines,
--    images, opening hours, events
-- =============================================================================

CREATE TABLE categories (
    id           BIGINT       GENERATED ALWAYS AS IDENTITY,
    kind         VARCHAR(20)  NOT NULL,
    name         VARCHAR(60)  NOT NULL,
    slug         VARCHAR(80)  NOT NULL,
    description  VARCHAR(300),
    sort_order   INTEGER      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_categories PRIMARY KEY (id),
    CONSTRAINT uq_categories_kind_slug UNIQUE (kind, slug),
    CONSTRAINT uq_categories_kind_name UNIQUE (kind, name),
    -- Target for composite foreign keys: lets places/events reference
    -- (id, kind) so the DATABASE guarantees a restaurant can never be put in
    -- the "Temples" category.
    CONSTRAINT uq_categories_id_kind UNIQUE (id, kind),
    CONSTRAINT ck_categories_kind CHECK (kind IN ('DESTINATION', 'RESTAURANT', 'EVENT')),
    CONSTRAINT ck_categories_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

-- -----------------------------------------------------------------------------
-- places: the shared PARENT of destinations and restaurants ("supertype").
-- Reviews, favourites, images and opening hours point here, so they work for
-- both kinds with real foreign keys. Hibernate: @Inheritance(strategy = JOINED).
-- -----------------------------------------------------------------------------
CREATE TABLE places (
    id                   BIGINT           GENERATED ALWAYS AS IDENTITY,
    place_type           VARCHAR(20)      NOT NULL,
    category_id          BIGINT           NOT NULL,
    name                 VARCHAR(120)     NOT NULL,
    slug                 VARCHAR(140)     NOT NULL,
    short_description    VARCHAR(200)     NOT NULL,
    description          VARCHAR(5000),
    address              VARCHAR(300),
    area                 VARCHAR(80),
    latitude             DOUBLE PRECISION NOT NULL,
    longitude            DOUBLE PRECISION NOT NULL,
    phone                VARCHAR(20),
    website_url          VARCHAR(500),
    status               VARCHAR(20)      NOT NULL DEFAULT 'DRAFT',
    -- Data honesty: where the details were checked (an official URL, or a
    -- note such as "Checked in person on 12 Dec 2026") and when.
    verification_status  VARCHAR(20)      NOT NULL DEFAULT 'UNVERIFIED',
    source               VARCHAR(500),
    last_verified_at     TIMESTAMPTZ,
    -- Opening hours are shown ONLY when hours_verified_at is set.
    hours_verified_at    TIMESTAMPTZ,
    hours_source         VARCHAR(500),
    -- Controlled denormalisation: kept in sync by the review service in the
    -- same transaction as the review. Average = rating_sum / review_count.
    rating_sum           INTEGER          NOT NULL DEFAULT 0,
    review_count         INTEGER          NOT NULL DEFAULT 0,
    -- Full-text search document, rebuilt automatically by PostgreSQL whenever
    -- the row changes. Weights: A = name (most important) ... D = description.
    -- Not mapped in Java (the app only queries it).
    search_vector        TSVECTOR GENERATED ALWAYS AS (
                             setweight(to_tsvector('english', coalesce(name, '')), 'A') ||
                             setweight(to_tsvector('english', coalesce(area, '')), 'B') ||
                             setweight(to_tsvector('english', coalesce(short_description, '')), 'C') ||
                             setweight(to_tsvector('english', coalesce(description, '')), 'D')
                         ) STORED,
    created_by           BIGINT,
    -- Optimistic locking (@Version): if two admins edit the same place, the
    -- second save fails with 409 instead of silently overwriting the first.
    version              INTEGER          NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ      NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ      NOT NULL DEFAULT now(),
    CONSTRAINT pk_places PRIMARY KEY (id),
    CONSTRAINT uq_places_slug UNIQUE (slug),
    -- Target for the child tables' composite foreign keys (see destinations).
    CONSTRAINT uq_places_id_type UNIQUE (id, place_type),
    CONSTRAINT fk_places_category FOREIGN KEY (category_id, place_type)
        REFERENCES categories (id, kind),
    CONSTRAINT fk_places_created_by FOREIGN KEY (created_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_places_type CHECK (place_type IN ('DESTINATION', 'RESTAURANT')),
    CONSTRAINT ck_places_status CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED')),
    CONSTRAINT ck_places_verification_status
        CHECK (verification_status IN ('UNVERIFIED', 'VERIFIED')),
    CONSTRAINT ck_places_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT ck_places_name CHECK (char_length(btrim(name)) >= 2),
    -- A generous box around Coimbatore district (and nearby day trips).
    -- Catches the classic bug of swapped latitude/longitude (77, 11).
    CONSTRAINT ck_places_coimbatore_region
        CHECK (latitude BETWEEN 10.0 AND 12.0 AND longitude BETWEEN 76.0 AND 78.0),
    -- Only http(s) links: blocks "javascript:..." links being stored and later
    -- rendered as clickable links.
    CONSTRAINT ck_places_website_url CHECK (website_url ~ '^https?://\S+$'),
    CONSTRAINT ck_places_source_not_blank CHECK (char_length(btrim(source)) > 0),
    CONSTRAINT ck_places_hours_source_not_blank CHECK (char_length(btrim(hours_source)) > 0),
    CONSTRAINT ck_places_verified_needs_source
        CHECK (verification_status = 'UNVERIFIED'
               OR (source IS NOT NULL AND last_verified_at IS NOT NULL)),
    CONSTRAINT ck_places_hours_need_source
        CHECK (hours_verified_at IS NULL OR hours_source IS NOT NULL),
    -- Every rating is 1..5, so the sum must lie between count*1 and count*5.
    -- Catches counter bugs in the service layer immediately.
    CONSTRAINT ck_places_rating_counters
        CHECK (review_count >= 0 AND rating_sum BETWEEN review_count AND 5 * review_count),
    CONSTRAINT ck_places_version CHECK (version >= 0)
);
CREATE INDEX ix_places_category_status ON places (category_id, status);
CREATE INDEX ix_places_type_status     ON places (place_type, status);
CREATE INDEX ix_places_location        ON places (latitude, longitude);
CREATE INDEX ix_places_search          ON places USING GIN (search_vector);
CREATE INDEX ix_places_name_trgm       ON places USING GIN (name gin_trgm_ops);
CREATE TRIGGER trg_places_updated_at BEFORE UPDATE ON places
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- -----------------------------------------------------------------------------
-- destinations / restaurants: CHILD tables, 1:1 with places (same primary key).
-- The extra place_type column is NOT mapped in Java. It is always the default
-- value, and exists only so the composite foreign key can check that the
-- parent row really is a destination (or restaurant). Result: a place can
-- never be both, and can never silently change type.
-- -----------------------------------------------------------------------------
CREATE TABLE destinations (
    place_id        BIGINT       NOT NULL,
    place_type      VARCHAR(20)  NOT NULL DEFAULT 'DESTINATION',
    is_hidden_gem   BOOLEAN      NOT NULL DEFAULT false,
    entry_fee_note  VARCHAR(200),
    CONSTRAINT pk_destinations PRIMARY KEY (place_id),
    CONSTRAINT fk_destinations_place FOREIGN KEY (place_id, place_type)
        REFERENCES places (id, place_type) ON DELETE CASCADE,
    CONSTRAINT ck_destinations_type CHECK (place_type = 'DESTINATION')
);
-- Partial index: only hidden gems are indexed, so it stays tiny.
CREATE INDEX ix_destinations_hidden_gems ON destinations (place_id) WHERE is_hidden_gem;

CREATE TABLE restaurants (
    place_id     BIGINT      NOT NULL,
    place_type   VARCHAR(20) NOT NULL DEFAULT 'RESTAURANT',
    -- 1 = budget ... 4 = expensive. NULL = unknown (we never guess).
    price_level  INTEGER,
    -- NULL = unknown.
    veg_type     VARCHAR(20),
    CONSTRAINT pk_restaurants PRIMARY KEY (place_id),
    CONSTRAINT fk_restaurants_place FOREIGN KEY (place_id, place_type)
        REFERENCES places (id, place_type) ON DELETE CASCADE,
    CONSTRAINT ck_restaurants_type CHECK (place_type = 'RESTAURANT'),
    -- A CHECK passes when the value is NULL, which is exactly "unknown".
    CONSTRAINT ck_restaurants_price_level CHECK (price_level BETWEEN 1 AND 4),
    CONSTRAINT ck_restaurants_veg_type CHECK (veg_type IN ('PURE_VEG', 'VEG_AND_NON_VEG'))
);

CREATE TABLE cuisines (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY,
    name        VARCHAR(60) NOT NULL,
    slug        VARCHAR(80) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_cuisines PRIMARY KEY (id),
    CONSTRAINT uq_cuisines_name UNIQUE (name),
    CONSTRAINT uq_cuisines_slug UNIQUE (slug),
    CONSTRAINT ck_cuisines_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$')
);

-- Many-to-many: a restaurant serves several cuisines; "Kongu" spans many restaurants.
CREATE TABLE restaurant_cuisines (
    restaurant_id  BIGINT NOT NULL,
    cuisine_id     BIGINT NOT NULL,
    CONSTRAINT pk_restaurant_cuisines PRIMARY KEY (restaurant_id, cuisine_id),
    CONSTRAINT fk_restaurant_cuisines_restaurant FOREIGN KEY (restaurant_id)
        REFERENCES restaurants (place_id) ON DELETE CASCADE,
    CONSTRAINT fk_restaurant_cuisines_cuisine FOREIGN KEY (cuisine_id)
        REFERENCES cuisines (id) ON DELETE RESTRICT
);
-- The primary key serves "cuisines of restaurant X". This serves the filter
-- "restaurants serving cuisine Y".
CREATE INDEX ix_restaurant_cuisines_cuisine ON restaurant_cuisines (cuisine_id);

CREATE TABLE place_images (
    id           BIGINT       GENERATED ALWAYS AS IDENTITY,
    place_id     BIGINT       NOT NULL,
    storage_key  VARCHAR(255) NOT NULL,
    alt_text     VARCHAR(250) NOT NULL,
    credit       VARCHAR(150) NOT NULL,
    license      VARCHAR(60)  NOT NULL,
    source_url   VARCHAR(500),
    sort_order   INTEGER      NOT NULL DEFAULT 0,
    is_cover     BOOLEAN      NOT NULL DEFAULT false,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_place_images PRIMARY KEY (id),
    CONSTRAINT uq_place_images_storage_key UNIQUE (storage_key),
    CONSTRAINT fk_place_images_place FOREIGN KEY (place_id)
        REFERENCES places (id) ON DELETE CASCADE,
    -- Accessibility: every image needs a real description for screen readers.
    CONSTRAINT ck_place_images_alt_text CHECK (char_length(btrim(alt_text)) >= 5),
    CONSTRAINT ck_place_images_source_url CHECK (source_url ~ '^https?://\S+$')
);
CREATE INDEX ix_place_images_place ON place_images (place_id, sort_order);
-- Partial UNIQUE index: only rows with is_cover = true are indexed, so each
-- place can have many images but at most ONE cover image.
CREATE UNIQUE INDEX uq_place_images_one_cover ON place_images (place_id) WHERE is_cover;
CREATE TRIGGER trg_place_images_updated_at BEFORE UPDATE ON place_images
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- Several rows per day are allowed (e.g. temples that close in the afternoon).
-- No row for a day (when hours are verified) means closed that day.
CREATE TABLE opening_hours (
    id           BIGINT      GENERATED ALWAYS AS IDENTITY,
    place_id     BIGINT      NOT NULL,
    -- ISO-8601: 1 = Monday ... 7 = Sunday (same numbers as java.time.DayOfWeek)
    day_of_week  INTEGER     NOT NULL,
    opens_at     TIME        NOT NULL,
    -- Earlier than opens_at = closes after midnight (18:00 -> 01:00).
    closes_at    TIME        NOT NULL,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_opening_hours PRIMARY KEY (id),
    CONSTRAINT fk_opening_hours_place FOREIGN KEY (place_id)
        REFERENCES places (id) ON DELETE CASCADE,
    -- Also serves as the index for "hours of place X".
    CONSTRAINT uq_opening_hours_slot UNIQUE (place_id, day_of_week, opens_at),
    CONSTRAINT ck_opening_hours_day CHECK (day_of_week BETWEEN 1 AND 7),
    -- 00:00 -> 00:00 means "open 24 hours". Any other equal pair is a mistake.
    CONSTRAINT ck_opening_hours_times CHECK (opens_at <> closes_at OR opens_at = TIME '00:00')
);
CREATE TRIGGER trg_opening_hours_updated_at BEFORE UPDATE ON opening_hours
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE events (
    id                     BIGINT           GENERATED ALWAYS AS IDENTITY,
    category_id            BIGINT           NOT NULL,
    -- Not mapped in Java; always 'EVENT'. Same trick as destinations.place_type.
    category_kind          VARCHAR(20)      NOT NULL DEFAULT 'EVENT',
    title                  VARCHAR(150)     NOT NULL,
    slug                   VARCHAR(170)     NOT NULL,
    summary                VARCHAR(250)     NOT NULL,
    description            VARCHAR(5000),
    organizer_name         VARCHAR(150)     NOT NULL,
    organizer_url          VARCHAR(500),
    mode                   VARCHAR(20)      NOT NULL,
    venue_name             VARCHAR(150),
    venue_address          VARCHAR(300),
    latitude               DOUBLE PRECISION,
    longitude              DOUBLE PRECISION,
    start_at               TIMESTAMPTZ      NOT NULL,
    end_at                 TIMESTAMPTZ      NOT NULL,
    registration_url       VARCHAR(500),
    registration_deadline  TIMESTAMPTZ,
    cover_image_key        VARCHAR(255),
    cover_image_alt        VARCHAR(250),
    status                 VARCHAR(20)      NOT NULL DEFAULT 'DRAFT',
    published_at           TIMESTAMPTZ,
    -- Data honesty: every event must cite where it was announced.
    source_url             VARCHAR(500)     NOT NULL,
    search_vector          TSVECTOR GENERATED ALWAYS AS (
                               setweight(to_tsvector('english', coalesce(title, '')), 'A') ||
                               setweight(to_tsvector('english', coalesce(organizer_name, '')), 'B') ||
                               setweight(to_tsvector('english', coalesce(summary, '')), 'C') ||
                               setweight(to_tsvector('english', coalesce(description, '')), 'D')
                           ) STORED,
    created_by             BIGINT,
    version                INTEGER          NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ      NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ      NOT NULL DEFAULT now(),
    CONSTRAINT pk_events PRIMARY KEY (id),
    CONSTRAINT uq_events_slug UNIQUE (slug),
    CONSTRAINT fk_events_category FOREIGN KEY (category_id, category_kind)
        REFERENCES categories (id, kind),
    CONSTRAINT fk_events_created_by FOREIGN KEY (created_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_events_category_kind CHECK (category_kind = 'EVENT'),
    CONSTRAINT ck_events_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT ck_events_mode CHECK (mode IN ('IN_PERSON', 'ONLINE', 'HYBRID')),
    CONSTRAINT ck_events_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CANCELLED')),
    CONSTRAINT ck_events_dates CHECK (end_at >= start_at),
    CONSTRAINT ck_events_deadline
        CHECK (registration_deadline IS NULL OR registration_deadline <= end_at),
    CONSTRAINT ck_events_venue_required CHECK (mode = 'ONLINE' OR venue_name IS NOT NULL),
    CONSTRAINT ck_events_coordinates_pair CHECK ((latitude IS NULL) = (longitude IS NULL)),
    CONSTRAINT ck_events_coimbatore_region
        CHECK (latitude BETWEEN 10.0 AND 12.0 AND longitude BETWEEN 76.0 AND 78.0),
    -- Only DRAFT events may lack a publish time (CANCELLED ones were published first).
    CONSTRAINT ck_events_published_at CHECK (status = 'DRAFT' OR published_at IS NOT NULL),
    CONSTRAINT ck_events_cover_alt CHECK (cover_image_key IS NULL OR cover_image_alt IS NOT NULL),
    CONSTRAINT ck_events_organizer_url CHECK (organizer_url ~ '^https?://\S+$'),
    CONSTRAINT ck_events_registration_url CHECK (registration_url ~ '^https?://\S+$'),
    CONSTRAINT ck_events_source_url CHECK (source_url ~ '^https?://\S+$'),
    CONSTRAINT ck_events_version CHECK (version >= 0)
);
CREATE INDEX ix_events_status_start   ON events (status, start_at);
CREATE INDEX ix_events_category_start ON events (category_id, start_at);
-- "Registration closing soon": only published events with a deadline are indexed.
CREATE INDEX ix_events_open_deadlines ON events (registration_deadline)
    WHERE status = 'PUBLISHED' AND registration_deadline IS NOT NULL;
CREATE INDEX ix_events_search         ON events USING GIN (search_vector);
CREATE INDEX ix_events_title_trgm     ON events USING GIN (title gin_trgm_ops);
CREATE TRIGGER trg_events_updated_at BEFORE UPDATE ON events
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();


-- =============================================================================
-- 3. ENGAGEMENT: reviews, favorites, place_views, search_history
-- =============================================================================

CREATE TABLE reviews (
    id                 BIGINT        GENERATED ALWAYS AS IDENTITY,
    place_id           BIGINT        NOT NULL,
    user_id            BIGINT        NOT NULL,
    rating             INTEGER       NOT NULL,
    title              VARCHAR(100),
    body               VARCHAR(2000),
    status             VARCHAR(20)   NOT NULL DEFAULT 'VISIBLE',
    moderated_by       BIGINT,
    moderated_at       TIMESTAMPTZ,
    moderation_reason  VARCHAR(300),
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT pk_reviews PRIMARY KEY (id),
    -- One review per user per place (the API turns a violation into 409 Conflict).
    -- Also serves as the index for "my reviews".
    CONSTRAINT uq_reviews_user_place UNIQUE (user_id, place_id),
    CONSTRAINT fk_reviews_place FOREIGN KEY (place_id)
        REFERENCES places (id) ON DELETE CASCADE,
    -- RESTRICT: deleting a reviewer would silently break the rating counters,
    -- so the service must remove their reviews first (or disable the account).
    CONSTRAINT fk_reviews_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reviews_moderated_by FOREIGN KEY (moderated_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_reviews_rating CHECK (rating BETWEEN 1 AND 5),
    CONSTRAINT ck_reviews_status CHECK (status IN ('VISIBLE', 'HIDDEN')),
    CONSTRAINT ck_reviews_body CHECK (char_length(btrim(body)) > 0),
    CONSTRAINT ck_reviews_hidden_needs_reason
        CHECK (status = 'VISIBLE' OR (moderation_reason IS NOT NULL AND moderated_at IS NOT NULL))
);
CREATE INDEX ix_reviews_place_created  ON reviews (place_id, created_at DESC);
CREATE INDEX ix_reviews_status_created ON reviews (status, created_at DESC);
CREATE TRIGGER trg_reviews_updated_at BEFORE UPDATE ON reviews
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- Saved places (covers "favourite destinations" AND "bookmarked restaurants").
CREATE TABLE favorites (
    user_id     BIGINT      NOT NULL,
    place_id    BIGINT      NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_favorites PRIMARY KEY (user_id, place_id),
    CONSTRAINT fk_favorites_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_favorites_place FOREIGN KEY (place_id)
        REFERENCES places (id) ON DELETE CASCADE
);
CREATE INDEX ix_favorites_place ON favorites (place_id);

-- Recently viewed: ONE row per user+place, updated with an "upsert"
-- (INSERT ... ON CONFLICT DO UPDATE), so the table cannot grow without limit.
CREATE TABLE place_views (
    user_id          BIGINT      NOT NULL,
    place_id         BIGINT      NOT NULL,
    view_count       INTEGER     NOT NULL DEFAULT 1,
    first_viewed_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_viewed_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_place_views PRIMARY KEY (user_id, place_id),
    CONSTRAINT fk_place_views_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_place_views_place FOREIGN KEY (place_id)
        REFERENCES places (id) ON DELETE CASCADE,
    CONSTRAINT ck_place_views_count CHECK (view_count >= 1),
    CONSTRAINT ck_place_views_times CHECK (last_viewed_at >= first_viewed_at)
);
CREATE INDEX ix_place_views_user_recent ON place_views (user_id, last_viewed_at DESC);
CREATE INDEX ix_place_views_place       ON place_views (place_id);

CREATE TABLE search_history (
    id            BIGINT       GENERATED ALWAYS AS IDENTITY,
    -- NULL = an anonymous visitor (kept only for "top searches" analytics).
    user_id       BIGINT,
    -- Stored normalised (trimmed, lower-case) so analytics can group equal searches.
    query         VARCHAR(200) NOT NULL,
    filters       JSONB        NOT NULL DEFAULT '{}'::jsonb,
    result_count  INTEGER      NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_search_history PRIMARY KEY (id),
    -- "Clear my history" and account deletion really delete the rows.
    CONSTRAINT fk_search_history_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_search_history_query
        CHECK (char_length(query) > 0 AND query = lower(btrim(query))),
    CONSTRAINT ck_search_history_filters CHECK (jsonb_typeof(filters) = 'object'),
    CONSTRAINT ck_search_history_result_count CHECK (result_count >= 0)
);
CREATE INDEX ix_search_history_user_recent ON search_history (user_id, created_at DESC)
    WHERE user_id IS NOT NULL;
CREATE INDEX ix_search_history_created ON search_history (created_at);


-- =============================================================================
-- 4. OPERATIONS: user_submissions, audit_logs
-- =============================================================================

-- A submission is a PROPOSAL, not live data. Its shape depends on its type,
-- so the details are JSONB. The backend validates them with a typed Java DTO
-- before saving, and an admin turns approved ones into real rows.
CREATE TABLE user_submissions (
    id               BIGINT       GENERATED ALWAYS AS IDENTITY,
    user_id          BIGINT       NOT NULL,
    submission_type  VARCHAR(30)  NOT NULL,
    target_place_id  BIGINT,
    target_event_id  BIGINT,
    payload          JSONB        NOT NULL,
    status           VARCHAR(20)  NOT NULL DEFAULT 'PENDING',
    reviewer_id      BIGINT,
    reviewer_note    VARCHAR(500),
    reviewed_at      TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_user_submissions PRIMARY KEY (id),
    CONSTRAINT fk_user_submissions_user FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_submissions_place FOREIGN KEY (target_place_id)
        REFERENCES places (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_submissions_event FOREIGN KEY (target_event_id)
        REFERENCES events (id) ON DELETE CASCADE,
    CONSTRAINT fk_user_submissions_reviewer FOREIGN KEY (reviewer_id)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_user_submissions_type CHECK (submission_type IN (
        'NEW_DESTINATION', 'NEW_RESTAURANT', 'NEW_EVENT', 'PLACE_CORRECTION', 'EVENT_CORRECTION')),
    CONSTRAINT ck_user_submissions_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    -- Must be a JSON object, and at most ~20 KB (stops abuse with huge payloads).
    CONSTRAINT ck_user_submissions_payload
        CHECK (jsonb_typeof(payload) = 'object' AND octet_length(payload::text) <= 20000),
    -- A correction points at exactly the thing it corrects; a new item points at nothing.
    CONSTRAINT ck_user_submissions_target CHECK (
        CASE submission_type
            WHEN 'PLACE_CORRECTION' THEN target_place_id IS NOT NULL AND target_event_id IS NULL
            WHEN 'EVENT_CORRECTION' THEN target_event_id IS NOT NULL AND target_place_id IS NULL
            ELSE target_place_id IS NULL AND target_event_id IS NULL
        END),
    -- PENDING <=> not reviewed yet.
    CONSTRAINT ck_user_submissions_review_state CHECK ((status = 'PENDING') = (reviewed_at IS NULL))
);
CREATE INDEX ix_user_submissions_status_created ON user_submissions (status, created_at);
CREATE INDEX ix_user_submissions_user           ON user_submissions (user_id, created_at DESC);
CREATE INDEX ix_user_submissions_place ON user_submissions (target_place_id)
    WHERE target_place_id IS NOT NULL;
CREATE INDEX ix_user_submissions_event ON user_submissions (target_event_id)
    WHERE target_event_id IS NOT NULL;
CREATE TRIGGER trg_user_submissions_updated_at BEFORE UPDATE ON user_submissions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- Audit log of administrative changes. Append-only: rows are written in the
-- SAME transaction as the change they describe, and can never be edited.
CREATE TABLE audit_logs (
    id             BIGINT       GENERATED ALWAYS AS IDENTITY,
    -- NULL = the system itself (e.g. the first-admin bootstrap at startup).
    actor_user_id  BIGINT,
    action         VARCHAR(30)  NOT NULL,
    entity_type    VARCHAR(40)  NOT NULL,
    entity_id      BIGINT       NOT NULL,
    before_state   JSONB,
    after_state    JSONB,
    request_id     VARCHAR(64),
    ip_address     VARCHAR(45),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_audit_logs PRIMARY KEY (id),
    -- RESTRICT: an admin who has made changes can be DISABLED but never
    -- deleted, so the log always knows who did what.
    CONSTRAINT fk_audit_logs_actor FOREIGN KEY (actor_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT ck_audit_logs_action CHECK (action IN (
        'CREATE', 'UPDATE', 'DELETE', 'ARCHIVE', 'RESTORE', 'PUBLISH', 'CANCEL',
        'HIDE', 'UNHIDE', 'APPROVE', 'REJECT')),
    CONSTRAINT ck_audit_logs_entity_type CHECK (entity_type ~ '^[A-Z][A-Z_]*$'),
    CONSTRAINT ck_audit_logs_has_state CHECK (before_state IS NOT NULL OR after_state IS NOT NULL)
);
CREATE INDEX ix_audit_logs_entity  ON audit_logs (entity_type, entity_id, created_at DESC);
CREATE INDEX ix_audit_logs_actor   ON audit_logs (actor_user_id, created_at DESC);
CREATE INDEX ix_audit_logs_created ON audit_logs (created_at DESC);

-- Enforce append-only at the database level, so even a bug in the app (or a
-- careless SQL session) cannot rewrite history.
CREATE FUNCTION prevent_audit_log_changes() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only: % is not allowed', TG_OP
        USING ERRCODE = 'restrict_violation',
              CONSTRAINT = 'audit_logs_append_only';
END;
$$;
CREATE TRIGGER trg_audit_logs_append_only BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_audit_log_changes();
CREATE TRIGGER trg_audit_logs_no_truncate BEFORE TRUNCATE ON audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION prevent_audit_log_changes();


-- =============================================================================
-- 5. updated_at triggers for the remaining tables that have updated_at
--    (places, place_images, opening_hours, events, reviews and
--    user_submissions got theirs above)
-- =============================================================================
CREATE TRIGGER trg_users_updated_at BEFORE UPDATE ON users
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_categories_updated_at BEFORE UPDATE ON categories
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_cuisines_updated_at BEFORE UPDATE ON cuisines
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
