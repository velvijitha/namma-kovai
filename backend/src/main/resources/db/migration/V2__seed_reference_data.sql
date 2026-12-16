-- =============================================================================
-- NAMMA KOVAI - V2: reference data
--
-- These are VOCABULARIES the app needs in order to work (role names, category
-- names, cuisine names). They are not facts about real businesses, places or
-- events, so they are safe to ship to production.
--
-- Real places, restaurants and events are NEVER seeded here: admins add them
-- through the app, each with its source. Development-only sample rows (with
-- obviously fake names) will live in a separate dev-profile location (Phase 5).
-- =============================================================================

INSERT INTO roles (name) VALUES
    ('CITIZEN'),
    ('ADMIN');

INSERT INTO categories (kind, name, slug, sort_order) VALUES
    ('DESTINATION', 'Tourist attractions', 'tourist-attractions', 1),
    ('DESTINATION', 'Temples',             'temples',             2),
    ('DESTINATION', 'Parks & nature',      'parks-nature',        3),
    ('DESTINATION', 'Shopping',            'shopping',            4),
    ('DESTINATION', 'Museums & culture',   'museums-culture',     5),
    ('RESTAURANT',  'Restaurant',          'restaurant',          1),
    ('RESTAURANT',  'Cafe',                'cafe',                2),
    ('RESTAURANT',  'Street food',         'street-food',         3),
    ('RESTAURANT',  'Local food spot',     'local-food-spot',     4),
    ('EVENT',       'College event',       'college-event',       1),
    ('EVENT',       'Technical symposium', 'technical-symposium', 2),
    ('EVENT',       'Hackathon',           'hackathon',           3),
    ('EVENT',       'Workshop',            'workshop',            4),
    ('EVENT',       'Competition',         'competition',         5),
    ('EVENT',       'Cultural event',      'cultural-event',      6);

-- "Hidden gem" is deliberately NOT a category: it is a flag on destinations,
-- because a temple or a park can also be a hidden gem.

INSERT INTO cuisines (name, slug) VALUES
    ('Kongu',             'kongu'),
    ('South Indian',      'south-indian'),
    ('Chettinad',         'chettinad'),
    ('Kerala',            'kerala'),
    ('North Indian',      'north-indian'),
    ('Indo-Chinese',      'indo-chinese'),
    ('Continental',       'continental'),
    ('Bakery & desserts', 'bakery-desserts'),
    ('Beverages',         'beverages');
