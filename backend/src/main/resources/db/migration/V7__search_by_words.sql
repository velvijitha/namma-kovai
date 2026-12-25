-- =============================================================================
-- V7: a search that works word by word (see PlaceSearch).
--
-- Until now the whole phrase had to stand in one field, exactly as typed. So
-- "biryani peelamedu" found nothing, and "rs puram" missed "R.S. Puram".
-- Now both the names and the search are tidied in the same way first, and every
-- word may be found in a different field.
-- =============================================================================

-- levenshtein() counts how many letters differ between two words. It is used for
-- "Did you mean ...?" and comes with PostgreSQL.
CREATE EXTENSION IF NOT EXISTS fuzzystrmatch;

-- "Domino’s Pizza – R.S. Puram" -> "dominos pizza rs puram", "Kites Café" -> "kites cafe".
--   1. translate() swaps accented letters for plain ones and drops dots and apostrophes.
--   2. Everything else that is not a letter or a number becomes one space.
--   3. Biryani is written in many ways on the signs here; they all become one.
-- IMMUTABLE promises the same answer every time. Only then may a stored column use it.
CREATE FUNCTION search_text(value TEXT) RETURNS TEXT
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
    RETURN btrim(regexp_replace(regexp_replace(
        translate(lower(value), 'áàâäãéèêëíìîïóòôöõúùûüñç.''’‘`', 'aaaaaeeeeiiiiooooouuuunc'),
        '[^[:alnum:]]+', ' ', 'g'),
        '\m(biriyani|briyani|biriani|biryaani|biriyaani)\M', 'biryani', 'g'));

-- What to look for in a text that starts with a space.
--   Up to three letters: the start of a word, so "rs" finds "rs puram" but not "burgers".
--   Longer: anywhere, so "puram" finds "gandhipuram". A plural also finds the singular:
--   "hospitals" looks for "hospital", "churches" for "church", "bakeries" for "baker".
CREATE FUNCTION search_pattern(word TEXT) RETURNS TEXT
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
    RETURN CASE
        WHEN char_length(word) <= 3 THEN '% ' || word || '%'
        WHEN char_length(word) = 4 THEN '%' || word || '%'
        WHEN char_length(word) >= 7 AND word LIKE '%ies' THEN '%' || left(word, -3) || '%'
        WHEN word ~ '(s|x|z|ch|sh)es$' THEN '%' || left(word, -2) || '%'
        WHEN word LIKE '%s' THEN '%' || left(word, -1) || '%'
        ELSE '%' || word || '%'
    END;

-- True when every word of the search is somewhere in the text. For the small tables
-- (events), where reading every row takes no time.
CREATE FUNCTION has_all_words(value TEXT, search TEXT) RETURNS BOOLEAN
    LANGUAGE sql IMMUTABLE PARALLEL SAFE
    RETURN coalesce((SELECT bool_and(' ' || search_text(value) LIKE search_pattern(word))
                     FROM string_to_table(search_text(search), ' ') AS word
                     WHERE word <> ''), false);

-- PostgreSQL fills this column by itself on every change. The first space lets a
-- pattern such as '% rs%' also find the first word.
ALTER TABLE places ADD COLUMN search_words TEXT NOT NULL GENERATED ALWAYS AS (
    ' ' || search_text(name || ' ' || coalesce(area, '') || ' ' || short_description)) STORED;

-- A trigram index splits text into groups of three letters ("bir", "iry", "rya" ...).
-- Like the index of a book, it answers "which places contain these letters?" without
-- reading every place. The old one on "name" was never used, because the search
-- compared lower(name).
DROP INDEX ix_places_name_trgm;
CREATE INDEX ix_places_search_words ON places USING GIN (search_words gin_trgm_ops);

-- Every index makes saving a little slower, so one that no query uses should go. The
-- search for events reads all of them (has_all_words): there are only a few.
DROP INDEX ix_events_title_trgm;
DROP INDEX ix_events_search;
