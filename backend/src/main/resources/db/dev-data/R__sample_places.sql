-- =============================================================================
-- Sample places for DEVELOPMENT ONLY, so that lists and pages are not empty while
-- you build. None of these places exist: the names, texts and map positions are
-- made up, and every name starts with "Sample". They have no ratings.
--
-- Only application-dev.yaml points Flyway at this folder. Tests and production
-- never load it.
--
-- "R__" = repeatable: Flyway runs the file again whenever it changes. Rows that are
-- already there stay as they are.
-- =============================================================================

WITH sample (category, name, slug, short_description, area, latitude, longitude, is_hidden_gem, entry_fee_note) AS (
    VALUES
    ('temples',             'Sample Hill Temple',    'sample-hill-temple',
     'Made-up temple for testing the app. It does not exist.',       'Sample West',    11.040, 76.880, FALSE, NULL),
    ('parks-nature',        'Sample Lake Park',      'sample-lake-park',
     'Made-up park for testing the app. It does not exist.',         'Sample Central', 10.995, 76.960, FALSE, 'Sample text: free entry'),
    ('parks-nature',        'Sample Quiet Stream',   'sample-quiet-stream',
     'Made-up hidden gem for testing the app. It does not exist.',   'Sample West',    10.950, 76.760, TRUE,  NULL),
    ('museums-culture',     'Sample Textile Museum', 'sample-textile-museum',
     'Made-up museum for testing the app. It does not exist.',       'Sample East',    11.025, 77.020, FALSE, 'Sample text: tickets at the door'),
    ('shopping',            'Sample Street Market',  'sample-street-market',
     'Made-up market for testing the app. It does not exist.',       'Sample Central', 11.005, 76.965, FALSE, NULL)
), new_places AS (
    INSERT INTO places (place_type, category_id, name, slug, short_description, area, latitude, longitude, status, source)
    SELECT 'DESTINATION', c.id, s.name, s.slug, s.short_description, s.area, s.latitude, s.longitude, 'ACTIVE',
           'Sample data for development'
    FROM sample s JOIN categories c ON c.kind = 'DESTINATION' AND c.slug = s.category
    ON CONFLICT (slug) DO NOTHING
    RETURNING id, slug
)
INSERT INTO destinations (place_id, is_hidden_gem, entry_fee_note)
SELECT p.id, s.is_hidden_gem, s.entry_fee_note
FROM new_places p JOIN sample s ON s.slug = p.slug;

WITH sample (category, name, slug, short_description, area, latitude, longitude, price_level, veg_type) AS (
    VALUES
    ('restaurant',      'Sample Banana Leaf Meals', 'sample-banana-leaf-meals',
     'Made-up restaurant for testing the app. It does not exist.',  'Sample Central', 11.010, 76.970, 2,             'PURE_VEG'),
    ('cafe',            'Sample Corner Cafe',       'sample-corner-cafe',
     'Made-up cafe for testing the app. It does not exist.',        'Sample East',    11.020, 77.000, 3,             'VEG_AND_NON_VEG'),
    ('street-food',     'Sample Evening Stall',     'sample-evening-stall',
     'Made-up food stall for testing the app. It does not exist.',  'Sample Central', 11.000, 76.955, 1,             NULL),
    ('local-food-spot', 'Sample Village Kitchen',   'sample-village-kitchen',
     'Made-up food spot for testing the app. It does not exist.',   'Sample South',   10.930, 76.980, NULL::integer, NULL)
), new_places AS (
    INSERT INTO places (place_type, category_id, name, slug, short_description, area, latitude, longitude, status, source)
    SELECT 'RESTAURANT', c.id, s.name, s.slug, s.short_description, s.area, s.latitude, s.longitude, 'ACTIVE',
           'Sample data for development'
    FROM sample s JOIN categories c ON c.kind = 'RESTAURANT' AND c.slug = s.category
    ON CONFLICT (slug) DO NOTHING
    RETURNING id, slug
)
INSERT INTO restaurants (place_id, price_level, veg_type)
SELECT p.id, s.price_level, s.veg_type
FROM new_places p JOIN sample s ON s.slug = p.slug;

INSERT INTO restaurant_cuisines (restaurant_id, cuisine_id)
SELECT p.id, c.id
FROM (VALUES
    ('sample-banana-leaf-meals', 'south-indian'),
    ('sample-banana-leaf-meals', 'kongu'),
    ('sample-corner-cafe',       'beverages'),
    ('sample-corner-cafe',       'bakery-desserts'),
    ('sample-village-kitchen',   'kongu')
) AS wanted (place_slug, cuisine_slug)
JOIN places p ON p.slug = wanted.place_slug
JOIN cuisines c ON c.slug = wanted.cuisine_slug
ON CONFLICT DO NOTHING;
