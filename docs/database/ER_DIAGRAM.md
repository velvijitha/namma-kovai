# The database

The PostgreSQL tables of namma kovai. The source of truth is the Flyway migrations in
[`db/migration`](../../backend/src/main/resources/db/migration): the numbered SQL files that Flyway runs
in order, once each. GitHub draws the diagrams below by itself.

| Version | What it did |
|---|---|
| V1 | Created the tables |
| V2 | Added the categories and cuisines |
| V3 | Added the city directory: areas, listings, a new events table |
| V4 | Added login sessions |
| V5 | Added five more shop categories |
| V6 | Added the results of the weekly map check |
| V7 | Added the word search and removed three indexes no query used |

This page shows the result after V7.

## How to read the diagrams

| Symbol | Meaning |
|---|---|
| `\|\|` | exactly one |
| `o\|` | zero or one |
| `o{` | zero or many |
| PK / FK / UK | primary key / foreign key / unique |

Example: `users ||--o{ reviews` means one user writes zero or many reviews, and
each review belongs to exactly one user.

The overview shows only tables and relationships. The four detailed diagrams
after it show the columns. To stay readable they leave out `created_at` /
`updated_at`, the "who did it" links `places.created_by`, `events.created_by`,
`reviews.moderated_by`, `user_submissions.reviewer_id` and `osm_sync_runs.requested_by`
(all of which point to `users`), and a few plain text fields such as phone numbers and web addresses.

## 1. Overview: all 22 tables

```mermaid
erDiagram
    direction LR
    users ||--o{ user_roles : "has"
    roles ||--o{ user_roles : "granted in"
    users ||--o{ refresh_tokens : "owns"
    categories ||--o{ places : "classifies"
    categories ||--o{ events : "classifies"
    places ||--o| destinations : "is a"
    places ||--o| restaurants : "is a"
    places ||--o| listings : "is a"
    areas |o--o{ places : "contains"
    areas |o--o{ events : "hosts"
    places |o--o{ events : "venue of"
    restaurants ||--o{ restaurant_cuisines : "serves"
    cuisines ||--o{ restaurant_cuisines : "served at"
    places ||--o{ place_images : "shown in"
    places ||--o{ opening_hours : "open during"
    users ||--o{ reviews : "writes"
    places ||--o{ reviews : "receives"
    users ||--o{ favorites : "saves"
    places ||--o{ favorites : "saved in"
    users ||--o{ place_views : "viewed"
    places ||--o{ place_views : "viewed in"
    users |o--o{ search_history : "searched"
    users ||--o{ user_submissions : "submits"
    places |o--o{ user_submissions : "corrected by"
    events |o--o{ user_submissions : "corrected by"
    users |o--o{ audit_logs : "performed"
    users |o--o{ osm_sync_runs : "started"
```

## 2. Identity: who you are and what you may do

```mermaid
erDiagram
    users ||--o{ user_roles : "has"
    roles ||--o{ user_roles : "granted in"
    users ||--o{ refresh_tokens : "owns"

    users {
        bigint id PK
        varchar email UK "stored lower-case"
        varchar password_hash "BCrypt hash only"
        varchar display_name
        varchar status "ACTIVE or DISABLED"
        timestamptz last_login_at
    }
    roles {
        bigint id PK
        varchar name UK "CITIZEN or ADMIN"
    }
    user_roles {
        bigint user_id PK "FK to users"
        bigint role_id PK "FK to roles"
    }
    refresh_tokens {
        bigint id PK
        bigint user_id FK
        uuid session_id "one login in one browser"
        varchar token_hash UK "SHA-256, never the raw token"
        timestamptz expires_at
        timestamptz revoked_at "when it was exchanged for the next one"
    }
```

## 3. Places and food: one parent table, three child tables

```mermaid
erDiagram
    direction LR
    categories ||--o{ places : "classifies"
    places ||--o| destinations : "is a"
    places ||--o| restaurants : "is a"
    places ||--o| listings : "is a"
    areas |o--o{ places : "contains"
    restaurants ||--o{ restaurant_cuisines : "serves"
    cuisines ||--o{ restaurant_cuisines : "served at"
    places ||--o{ place_images : "shown in"
    places ||--o{ opening_hours : "open during"

    areas {
        bigint id PK
        varchar slug UK
        varchar name UK
        varchar description
        integer sort_order
    }
    categories {
        bigint id PK
        varchar kind "DESTINATION, RESTAURANT, LISTING or EVENT"
        varchar section "page of the website: FOOD, STAYS, VISIT, ..."
        varchar name
        varchar slug "unique within a kind"
        integer sort_order
    }
    places {
        bigint id PK
        varchar place_type "DESTINATION, RESTAURANT or LISTING"
        bigint category_id FK "kind must match place_type"
        varchar name
        varchar slug UK
        varchar short_description
        varchar description
        varchar address
        varchar area "text shown on the card"
        bigint area_id FK "null if the area is unknown"
        varchar scope "CITY or DISTRICT (day trip)"
        double latitude "null if there is no map pin"
        double longitude "null if there is no map pin"
        varchar status "DRAFT, ACTIVE or ARCHIVED"
        varchar closure "TEMPORARILY_CLOSED, PERMANENTLY_CLOSED or null"
        varchar verification_status "NEEDS_VERIFICATION, PLATFORM_CONFIRMED or VERIFIED"
        varchar source "where details were verified"
        timestamptz last_verified_at
        timestamptz hours_verified_at "hours shown only if set"
        varchar hours_source
        integer rating_sum
        integer review_count
        tsvector search_vector "generated, for full-text search"
        text search_words "generated, tidied name + area + short text"
        integer version "optimistic locking"
    }
    destinations {
        bigint place_id PK "FK to places"
        boolean is_hidden_gem
        varchar entry_fee_note
    }
    restaurants {
        bigint place_id PK "FK to places"
        integer price_level "1 to 4, null if unknown"
        varchar veg_type "null if unknown"
    }
    listings {
        bigint place_id PK "FK to places"
    }
    cuisines {
        bigint id PK
        varchar name UK
        varchar slug UK
    }
    restaurant_cuisines {
        bigint restaurant_id PK "FK to restaurants"
        bigint cuisine_id PK "FK to cuisines"
    }
    place_images {
        bigint id PK
        bigint place_id FK
        varchar storage_key UK
        varchar alt_text "required"
        varchar credit
        varchar license
        boolean is_cover "at most one per place"
        integer sort_order
    }
    opening_hours {
        bigint id PK
        bigint place_id FK
        integer day_of_week "1 Monday to 7 Sunday"
        time opens_at
        time closes_at "earlier than opens_at means after midnight"
    }
```

## 4. Events and hackathons

Most event listings give only dates. Times, organiser, mode and venue stay empty until
someone confirms them, because we do not invent them.

```mermaid
erDiagram
    categories ||--o{ events : "classifies"
    places |o--o{ events : "venue of"
    areas |o--o{ events : "hosts"

    events {
        bigint id PK
        bigint category_id FK "must be an EVENT category"
        varchar title
        varchar slug UK
        varchar summary
        varchar organizer_name "null if unknown"
        varchar mode "IN_PERSON, ONLINE, HYBRID or null"
        varchar venue_name "null if unknown"
        bigint venue_place_id FK "the venue's own page, if listed"
        bigint area_id FK
        date start_date
        date end_date
        time start_time "null if not announced"
        time end_time "null if not announced"
        varchar date_note
        varchar registration_url
        date registration_deadline
        varchar price_note "null if unknown"
        varchar status "DRAFT, PUBLISHED, POSTPONED, CANCELLED or ARCHIVED"
        varchar verification_status
        varchar source_url "required"
        timestamptz last_checked_at
        tsvector search_vector "generated"
        integer version
    }
```

## 5. Engagement and operations

```mermaid
erDiagram
    direction LR
    users ||--o{ reviews : "writes"
    places ||--o{ reviews : "receives"
    users ||--o{ favorites : "saves"
    places ||--o{ favorites : "saved in"
    users ||--o{ place_views : "viewed"
    places ||--o{ place_views : "viewed in"
    users |o--o{ search_history : "searched"
    users ||--o{ user_submissions : "submits"
    places |o--o{ user_submissions : "corrected by"
    events |o--o{ user_submissions : "corrected by"
    users |o--o{ audit_logs : "performed"
    users |o--o{ osm_sync_runs : "started"

    reviews {
        bigint id PK
        bigint place_id FK
        bigint user_id FK "one review per user per place"
        integer rating "1 to 5"
        varchar title
        varchar body
        varchar status "VISIBLE or HIDDEN"
        varchar moderation_reason "required when HIDDEN"
    }
    favorites {
        bigint user_id PK "FK to users"
        bigint place_id PK "FK to places"
    }
    place_views {
        bigint user_id PK "FK to users"
        bigint place_id PK "FK to places"
        integer view_count
        timestamptz last_viewed_at
    }
    search_history {
        bigint id PK
        bigint user_id FK "null for anonymous visitors"
        varchar query "trimmed, lower-case"
        jsonb filters
        integer result_count
    }
    user_submissions {
        bigint id PK
        bigint user_id FK
        varchar submission_type
        bigint target_place_id FK "place corrections only"
        bigint target_event_id FK "event corrections only"
        jsonb payload
        varchar status "PENDING, APPROVED or REJECTED"
        timestamptz reviewed_at
    }
    audit_logs {
        bigint id PK
        bigint actor_user_id FK "null means the system"
        varchar action
        varchar entity_type
        bigint entity_id
        jsonb before_state
        jsonb after_state
        varchar request_id
    }
    osm_sync_runs {
        bigint id PK
        varchar run_trigger "SCHEDULE or ADMIN"
        varchar status "SUCCEEDED or FAILED"
        timestamptz started_at
        timestamptz finished_at
        timestamptz map_date "how fresh the map was"
        integer added
        integer already_listed
        integer duplicates
        integer not_sorted
        jsonb added_places
        jsonb missing_places "gone from the map, only reported"
        varchar message "why it failed"
    }
```

## Tables at a glance

| Group | Table | One row means | Key rules |
|---|---|---|---|
| Identity | `users` | one account | e-mail unique and lower-case; only password hashes fit |
| | `roles` | one role (CITIZEN, ADMIN) | name unique |
| | `user_roles` | "user U has role R" | composite PK, so no duplicates |
| | `refresh_tokens` | one token of a login session | stores a SHA-256 hash only; every token belongs to a session |
| Content | `areas` | one neighbourhood | name and slug unique |
| | `categories` | one category of one kind | unique per kind; (id, kind) is a FK target; section must fit the kind |
| | `places` | one destination, restaurant or listing (shared parent) | category kind must match; map pin optional, inside the Coimbatore region; verified needs a pin, a source and a date |
| | `destinations` | destination-only details | 1:1 with places; parent must be a DESTINATION |
| | `restaurants` | restaurant-only details | 1:1 with places; price 1 to 4 or unknown |
| | `listings` | a hotel, college, hospital, cinema ... | 1:1 with places; no fields of its own yet |
| | `cuisines` | one cuisine (Kongu, Chettinad ...) | name and slug unique |
| | `restaurant_cuisines` | "restaurant serves cuisine" | composite PK |
| | `place_images` | one photo | alt text required; at most one cover per place |
| | `opening_hours` | one open period on one weekday | day 1 to 7; several periods per day allowed |
| | `events` | one event or hackathon | end not before start; source URL required |
| Engagement | `reviews` | one user's review of one place | rating 1 to 5; one per user per place |
| | `favorites` | "user saved place" | composite PK |
| | `place_views` | "user viewed place" (latest + count) | one row per pair, updated by upsert |
| | `search_history` | one search | normalised query; user may be null |
| Operations | `user_submissions` | one suggestion or correction | target rules depend on type |
| | `audit_logs` | one admin change | append-only, enforced by triggers |
| | `osm_sync_runs` | one weekly map check | finished not before it started; counts never negative |

## The design decisions

1. **One `places` parent table, three child tables.** Reviews, favourites, images and
   opening hours work for destinations, restaurants and listings with real foreign keys,
   with no duplicated tables. A composite foreign key `(place_id, place_type)`
   guarantees that a place is never two kinds and never silently changes type.
2. **Categories, flags and cuisines are different things.** A category is the
   single "type" (Temples, Cafe, Hackathon). "Hidden gem" is a flag, because a
   temple can also be a hidden gem. Cuisines are many-to-many, so a "Kongu"
   filter works across cafes, stalls and restaurants.
3. **Rating counters on `places`** (`rating_sum`, `review_count`) make list pages fast.
   The review service updates them in the same transaction as the review, and a
   CHECK constraint catches impossible values.
4. **Archive, don't delete.** Places use `status = ARCHIVED`, which keeps their
   reviews and history.
5. **Data honesty is enforced by the database.** `VERIFIED` requires a source and a
   date, verified opening hours require a source, and events require a source URL.
6. **Optimistic locking.** `version` on places and events means the second of two
   simultaneous admin edits fails instead of overwriting the first.
7. **A login is a session.** All refresh tokens of one login share a `session_id`. A copied
   token ends that session only. Tokens from before V4 share one session per user, because
   they cannot be traced back to their login.

## What happens on delete

| Deleting... | Effect |
|---|---|
| a user | roles, tokens, favourites, views, own searches, own submissions are deleted (CASCADE). **Blocked** if the user has reviews or audit entries (RESTRICT): disable the account instead |
| a place | child row, images, hours, favourites, views, reviews and corrections are deleted (CASCADE). Normally places are archived, not deleted |
| an area | its places and events stay, without an area (SET NULL) |
| a category or cuisine still in use | **blocked** |
| an audit log row | **always blocked** (trigger), as are UPDATE and TRUNCATE |

## Indexes

| Index | Serves |
|---|---|
| `uq_users_email` | login lookup |
| `uq_places_slug`, `uq_events_slug` | detail pages (`/places/:slug`) |
| `ix_places_category_status`, `ix_places_type_status` | listing pages and filters |
| `ix_places_search_words` (GIN, trigram) | the search: each word anywhere in the name, area or short text |
| `ix_places_search` (GIN) | the search: words that are only in the long description |
| `ix_places_location` | places within some kilometres of a point ("Eat close by") |
| `ix_destinations_hidden_gems` (partial) | hidden-gems page |
| `ix_restaurant_cuisines_cuisine` | cuisine filter |
| `ix_reviews_place_created` | reviews on a detail page |
| `ix_reviews_status_created` | moderation queue |
| `ix_events_status_dates`, `ix_events_category_start` | upcoming and past events, category filter |
| `ix_places_area_status` | area pages |
| `ix_categories_section` | category chips of a section |
| `ix_refresh_tokens_session` | ending one login session |
| `ix_place_views_user_recent` | "recently viewed" |
| `ix_search_history_user_recent`, `ix_search_history_created` | my history, analytics |
| `ix_user_submissions_status_created` | admin submissions inbox |
| `ix_audit_logs_entity`, `ix_audit_logs_actor` | history of one item or one admin |
| `ix_audit_logs_created` | the change log, newest first |

The rest (`ix_favorites_place`, `ix_user_roles_role` and the like) sit on foreign keys, so that
deleting a row does not have to read a whole table. To see how often each index is used:

```sql
SELECT relname, indexrelname, idx_scan FROM pg_stat_user_indexes ORDER BY relname, idx_scan DESC;
```

PostgreSQL reads a small table from start to end even when it has an index, because that is faster.
