-- =============================================================================
-- V6: results of the weekly OpenStreetMap check (see OsmSyncService).
--
-- Each run asks OpenStreetMap for every named place around Coimbatore, adds the
-- ones we do not have yet, and lists places that have gone from the map. One row
-- per run, so an admin can see what changed and when.
-- =============================================================================

CREATE TABLE osm_sync_runs (
    id              BIGINT        GENERATED ALWAYS AS IDENTITY,
    run_trigger     VARCHAR(20)   NOT NULL,
    -- The admin who pressed "run now". NULL for the weekly schedule.
    requested_by    BIGINT,
    status          VARCHAR(20)   NOT NULL,
    started_at      TIMESTAMPTZ   NOT NULL,
    finished_at     TIMESTAMPTZ   NOT NULL,
    -- How fresh OpenStreetMap's data was. NULL when the run failed before an answer came.
    map_date        TIMESTAMPTZ,
    elements        INTEGER       NOT NULL DEFAULT 0,
    added           INTEGER       NOT NULL DEFAULT 0,
    already_listed  INTEGER       NOT NULL DEFAULT 0,
    duplicates      INTEGER       NOT NULL DEFAULT 0,
    not_sorted      INTEGER       NOT NULL DEFAULT 0,
    failed          INTEGER       NOT NULL DEFAULT 0,
    -- [{id, slug, name, source}], at most 200 each. The audit log has every change.
    added_places    JSONB         NOT NULL DEFAULT '[]',
    missing_places  JSONB         NOT NULL DEFAULT '[]',
    message         VARCHAR(500),
    CONSTRAINT pk_osm_sync_runs PRIMARY KEY (id),
    CONSTRAINT fk_osm_sync_runs_requested_by FOREIGN KEY (requested_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_osm_sync_runs_trigger CHECK (run_trigger IN ('SCHEDULE', 'ADMIN')),
    CONSTRAINT ck_osm_sync_runs_status CHECK (status IN ('SUCCEEDED', 'FAILED')),
    CONSTRAINT ck_osm_sync_runs_times CHECK (finished_at >= started_at),
    CONSTRAINT ck_osm_sync_runs_counts CHECK (elements >= 0 AND added >= 0 AND already_listed >= 0
        AND duplicates >= 0 AND not_sorted >= 0 AND failed >= 0),
    CONSTRAINT ck_osm_sync_runs_lists CHECK (jsonb_typeof(added_places) = 'array'
        AND jsonb_typeof(missing_places) = 'array')
);
