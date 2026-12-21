-- =============================================================================
-- V3: the city directory from the research document "Coimbatore City Guide
-- Website Research" (snapshot of 17 December 2026).
--
-- 1. Sections: every category belongs to one part of the website (Food, Stays,
--    Education, ...). The kind still decides which Java class a place is.
-- 2. A third kind of place, LISTING, for hotels, colleges, hospitals, cinemas and
--    everything else that needs no fields of its own.
-- 3. Areas (neighbourhoods) with their own pages.
-- 4. Places may be published WITHOUT a map pin, clearly labelled "Needs
--    verification". The website then offers a map SEARCH instead of a pin.
-- 5. Three verification levels instead of two, plus "temporarily / permanently
--    closed".
-- 6. The events table is rebuilt (it was still empty): many event listings give
--    only dates, no times, organiser or mode, and we must not invent those.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Sections
-- -----------------------------------------------------------------------------
ALTER TABLE categories ADD COLUMN section VARCHAR(20);

UPDATE categories SET section = CASE
    WHEN kind = 'RESTAURANT' THEN 'FOOD'
    WHEN kind = 'EVENT'      THEN 'EVENTS'
    WHEN slug = 'shopping'   THEN 'SHOPPING'
    ELSE 'VISIT'
END;

ALTER TABLE categories ALTER COLUMN section SET NOT NULL;

ALTER TABLE categories DROP CONSTRAINT ck_categories_kind;
ALTER TABLE categories ADD CONSTRAINT ck_categories_kind
    CHECK (kind IN ('DESTINATION', 'RESTAURANT', 'LISTING', 'EVENT'));

-- Each kind fits only some sections, so a hotel category can never end up in Food.
ALTER TABLE categories ADD CONSTRAINT ck_categories_section CHECK (
       (kind = 'DESTINATION' AND section IN ('VISIT', 'SHOPPING'))
    OR (kind = 'RESTAURANT'  AND section = 'FOOD')
    OR (kind = 'EVENT'       AND section = 'EVENTS')
    OR (kind = 'LISTING'     AND section IN ('STAYS', 'EDUCATION', 'CAREERS', 'HEALTH',
                                             'ENTERTAINMENT', 'SPORTS', 'SERVICES', 'TRANSPORT')));

CREATE INDEX ix_categories_section ON categories (section, sort_order);

-- Existing categories get the names the research document uses. Slugs stay, so
-- old links keep working, except "shopping", which is now only for malls.
UPDATE categories SET slug = 'malls', name = 'Malls', sort_order = 1
    WHERE kind = 'DESTINATION' AND slug = 'shopping';
UPDATE categories SET name = 'Landmarks & attractions', sort_order = 1
    WHERE kind = 'DESTINATION' AND slug = 'tourist-attractions';
UPDATE categories SET name = 'Temples', sort_order = 2
    WHERE kind = 'DESTINATION' AND slug = 'temples';
UPDATE categories SET name = 'Museums & science', sort_order = 4
    WHERE kind = 'DESTINATION' AND slug = 'museums-culture';
UPDATE categories SET name = 'Parks, lakes & gardens', sort_order = 5
    WHERE kind = 'DESTINATION' AND slug = 'parks-nature';
UPDATE categories SET name = 'Restaurants', sort_order = 1
    WHERE kind = 'RESTAURANT' AND slug = 'restaurant';
UPDATE categories SET name = 'Cafes', sort_order = 3
    WHERE kind = 'RESTAURANT' AND slug = 'cafe';
UPDATE categories SET name = 'Street food', sort_order = 7
    WHERE kind = 'RESTAURANT' AND slug = 'street-food';
UPDATE categories SET name = 'Local food spots', sort_order = 8
    WHERE kind = 'RESTAURANT' AND slug = 'local-food-spot';

INSERT INTO categories (kind, section, slug, name, sort_order, description) VALUES
    -- Places to visit
    ('DESTINATION', 'VISIT', 'worship',          'Mosques, churches & gurudwaras', 3, NULL),
    ('DESTINATION', 'VISIT', 'waterfalls-dams',  'Waterfalls & dams',              6,
     'Forest-managed sites. Access, timings and seasonal closures change: check before you go.'),
    ('DESTINATION', 'VISIT', 'hills-wildlife',   'Hills, forests & wildlife',      7,
     'Permits and seasonal rules apply in reserves and on trekking routes.'),
    ('DESTINATION', 'VISIT', 'theme-parks',      'Theme & water parks',            8, NULL),
    -- Shopping
    ('DESTINATION', 'SHOPPING', 'markets', 'Markets & shopping streets', 2,
     'Textiles, sarees, jewellery, wholesale trade and local produce.'),
    -- Food
    ('RESTAURANT', 'FOOD', 'mess',          'Messes & tiffin',       2, NULL),
    ('RESTAURANT', 'FOOD', 'bakery',        'Bakeries & sweets',     4, NULL),
    ('RESTAURANT', 'FOOD', 'desserts',      'Desserts & ice cream',  5, NULL),
    ('RESTAURANT', 'FOOD', 'tea-juice',     'Tea & juice',           6, NULL),
    ('RESTAURANT', 'FOOD', 'quick-service', 'Fast food chains',      9, NULL),
    ('RESTAURANT', 'FOOD', 'buffet',        'Barbecue & buffets',   10, NULL),
    ('RESTAURANT', 'FOOD', 'hotel-dining',  'Hotel restaurants',    11, NULL),
    ('RESTAURANT', 'FOOD', 'restobar',      'Bars & restobars',     12, NULL),
    ('RESTAURANT', 'FOOD', 'food-court',    'Food courts',          13, NULL),
    ('RESTAURANT', 'FOOD', 'cloud-kitchen', 'Cloud kitchens',       14, NULL),
    -- Hotels & stays
    ('LISTING', 'STAYS', 'premium-hotels',     'Luxury & premium hotels',   1, NULL),
    ('LISTING', 'STAYS', 'business-hotels',    'Business & airport hotels', 2, NULL),
    ('LISTING', 'STAYS', 'mid-range-hotels',   'Mid-range hotels',          3, NULL),
    ('LISTING', 'STAYS', 'budget-stays',       'Budget hotels & lodges',    4, NULL),
    ('LISTING', 'STAYS', 'hostels',            'Hostels & student stays',   5, NULL),
    ('LISTING', 'STAYS', 'service-apartments', 'Service apartments',        6, NULL),
    ('LISTING', 'STAYS', 'homestays',          'Homestays & guest houses',  7, NULL),
    ('LISTING', 'STAYS', 'resorts',            'Resorts & farm stays',      8, NULL),
    -- Education
    ('LISTING', 'EDUCATION', 'universities',         'Universities',                        1, NULL),
    ('LISTING', 'EDUCATION', 'engineering-colleges', 'Engineering & technology colleges',   2, NULL),
    ('LISTING', 'EDUCATION', 'arts-science-colleges','Arts, science & management colleges', 3, NULL),
    ('LISTING', 'EDUCATION', 'medical-colleges',     'Medical & health science colleges',   4,
     'Medicine, nursing, pharmacy, physiotherapy and allied health sciences.'),
    ('LISTING', 'EDUCATION', 'law-colleges',         'Law colleges',                        5, NULL),
    ('LISTING', 'EDUCATION', 'schools',              'Schools',                             6,
     'CBSE, CISCE, State Board, Matriculation, Anglo-Indian, international, government and corporation schools.'),
    ('LISTING', 'EDUCATION', 'polytechnics',         'Polytechnics & ITIs',                 7, NULL),
    ('LISTING', 'EDUCATION', 'agri-vet',             'Agriculture & veterinary education',  8, NULL),
    -- Courses & careers
    ('LISTING', 'CAREERS', 'it-training',      'Software, AI & cloud training', 1,
     'Java, Python, full-stack, data science, machine learning, AWS, Azure, DevOps, testing and cybersecurity.'),
    ('LISTING', 'CAREERS', 'exam-coaching',    'GATE & technical exams',        2, NULL),
    ('LISTING', 'CAREERS', 'government-exams', 'UPSC, TNPSC & government exams', 3,
     'Civil services, TNPSC, SSC, banking and railway recruitment exams.'),
    ('LISTING', 'CAREERS', 'medical-entrance', 'NEET coaching',                 4, NULL),
    ('LISTING', 'CAREERS', 'language-coaching','Languages & overseas tests',    5,
     'IELTS, TOEFL, OET, GRE, German, Japanese and spoken English.'),
    ('LISTING', 'CAREERS', 'business-skills',  'Accounting & business skills',  6,
     'Tally, GST, taxation, Excel and finance.'),
    ('LISTING', 'CAREERS', 'design-courses',   'Design & creative courses',     7,
     'UI/UX, graphic design, 3D, animation and video editing.'),
    ('LISTING', 'CAREERS', 'trade-skills',     'Industrial & technical trades', 8,
     'CNC, PLC, CAD/CAM, robotics, automation, welding and technician skills.'),
    ('LISTING', 'CAREERS', 'soft-skills',      'Aptitude & interview skills',   9, NULL),
    ('LISTING', 'CAREERS', 'tech-parks',       'IT & tech parks',              10, NULL),
    ('LISTING', 'CAREERS', 'incubators',       'Incubators & startup hubs',    11, NULL),
    ('LISTING', 'CAREERS', 'coworking',        'Coworking spaces',             12, NULL),
    -- Healthcare
    ('LISTING', 'HEALTH', 'hospitals',            'Multispeciality hospitals',   1, NULL),
    ('LISTING', 'HEALTH', 'government-hospitals', 'Government hospitals',        2, NULL),
    ('LISTING', 'HEALTH', 'specialty-hospitals',  'Specialty hospitals',         3, NULL),
    ('LISTING', 'HEALTH', 'eye-care',             'Eye hospitals & opticians',   4, NULL),
    ('LISTING', 'HEALTH', 'clinics',              'Clinics & family doctors',    5, NULL),
    ('LISTING', 'HEALTH', 'dental',               'Dental clinics',              6, NULL),
    ('LISTING', 'HEALTH', 'skin-clinics',         'Skin clinics',                7, NULL),
    ('LISTING', 'HEALTH', 'physiotherapy',        'Physiotherapy & rehab',       8, NULL),
    ('LISTING', 'HEALTH', 'orthopaedic-clinics',  'Orthopaedic & sports injury', 9, NULL),
    ('LISTING', 'HEALTH', 'maternity',            'Maternity & women''s health', 10, NULL),
    ('LISTING', 'HEALTH', 'children-clinics',     'Children''s clinics',         11, NULL),
    ('LISTING', 'HEALTH', 'mental-health',        'Mental health & counselling', 12, NULL),
    ('LISTING', 'HEALTH', 'diagnostics',          'Labs & scan centres',         13, NULL),
    ('LISTING', 'HEALTH', 'blood-banks',          'Blood banks',                 14, NULL),
    ('LISTING', 'HEALTH', 'pharmacies',           'Pharmacies',                  15, NULL),
    ('LISTING', 'HEALTH', 'home-nursing',         'Home nursing & elder care',   16, NULL),
    ('LISTING', 'HEALTH', 'ambulance',            'Ambulance services',          17, NULL),
    ('LISTING', 'HEALTH', 'veterinary',           'Vets & pet clinics',          18, NULL),
    -- Movies & entertainment
    ('LISTING', 'ENTERTAINMENT', 'cinemas',       'Cinemas',                     1, NULL),
    ('LISTING', 'ENTERTAINMENT', 'gaming',        'Gaming, arcades & bowling',   2, NULL),
    ('LISTING', 'ENTERTAINMENT', 'play-centres',  'Indoor play centres',         3, NULL),
    ('LISTING', 'ENTERTAINMENT', 'escape-rooms',  'Escape rooms & VR',           4, NULL),
    ('LISTING', 'ENTERTAINMENT', 'hobby-classes', 'Dance, art & hobby classes',  5, NULL),
    ('LISTING', 'ENTERTAINMENT', 'halls',         'Auditoriums & cultural halls',6, NULL),
    -- Sports & fitness
    ('LISTING', 'SPORTS', 'stadiums',          'Stadiums & public facilities',    1, NULL),
    ('LISTING', 'SPORTS', 'sports-academies',  'Sports academies',                2, NULL),
    ('LISTING', 'SPORTS', 'turfs',             'Football & cricket turfs',        3,
     'Turf grounds, box cricket, nets, clubs and leagues.'),
    ('LISTING', 'SPORTS', 'gyms',              'Gyms & fitness',                  4,
     'Strength training, personal training, women-only timings and functional training.'),
    ('LISTING', 'SPORTS', 'yoga',              'Yoga & wellness',                 5, NULL),
    ('LISTING', 'SPORTS', 'badminton',         'Badminton courts',                6, NULL),
    ('LISTING', 'SPORTS', 'swimming',          'Swimming pools',                  7, NULL),
    ('LISTING', 'SPORTS', 'courts',            'Tennis, basketball & volleyball', 8, NULL),
    ('LISTING', 'SPORTS', 'athletics',         'Skating & athletics',             9, NULL),
    ('LISTING', 'SPORTS', 'martial-arts',      'Martial arts',                   10, NULL),
    ('LISTING', 'SPORTS', 'outdoor-adventure', 'Cycling, trekking & adventure',  11, NULL),
    ('LISTING', 'SPORTS', 'motorsport',        'Motorsport',                     12, NULL),
    -- Businesses & services
    ('LISTING', 'SERVICES', 'government-offices', 'Government offices & e-Sevai', 1,
     'Corporation zone offices, district administration, taluk offices, e-Sevai centres and registration offices.'),
    ('LISTING', 'SERVICES', 'police-safety',      'Police & fire stations',      2,
     'Police stations, traffic police, women police stations, fire and rescue.'),
    ('LISTING', 'SERVICES', 'banks',              'Banks & ATMs',                3,
     'Banks, ATMs, cooperative banks and insurance branches.'),
    ('LISTING', 'SERVICES', 'post-courier',       'Post offices & couriers',     4, NULL),
    ('LISTING', 'SERVICES', 'legal',              'Lawyers & legal aid',         5,
     'Advocates, law firms, notaries, legal aid and consumer support.'),
    ('LISTING', 'SERVICES', 'real-estate',        'Real estate & rentals',       6, NULL),
    ('LISTING', 'SERVICES', 'home-services',      'Home repairs & cleaning',     7,
     'Electricians, plumbers, carpenters, AC and appliance repair, pest control and cleaning.'),
    ('LISTING', 'SERVICES', 'vehicle-services',   'Car & bike services',         8,
     'Workshops, tyres, batteries, towing, washing and EV service.'),
    ('LISTING', 'SERVICES', 'pets',               'Pet care',                    9,
     'Grooming, boarding, pet stores, adoption and animal welfare.'),
    ('LISTING', 'SERVICES', 'family-care',        'Daycare & senior care',      10, NULL),
    ('LISTING', 'SERVICES', 'weddings',           'Wedding halls & services',   11,
     'Marriage halls, catering, photographers, decorators, makeup artists and planners.'),
    ('LISTING', 'SERVICES', 'essentials',         'Supermarkets & essentials',  12,
     'Groceries, supermarkets, hardware, stationery and convenience stores.'),
    ('LISTING', 'SERVICES', 'connectivity',       'Internet & mobile',          13,
     'Broadband, mobile operators, gas and utility service contacts.'),
    ('LISTING', 'SERVICES', 'employment',         'Jobs & recruitment',         14,
     'Recruitment agencies, job centres and internship providers.'),
    -- Transport
    ('LISTING', 'TRANSPORT', 'airport',          'Airport',                        1, NULL),
    ('LISTING', 'TRANSPORT', 'railway-stations', 'Railway stations',               2, NULL),
    ('LISTING', 'TRANSPORT', 'bus-stands',       'Bus stands',                     3, NULL),
    ('LISTING', 'TRANSPORT', 'taxis-rentals',    'Taxis & vehicle rentals',        4, NULL),
    ('LISTING', 'TRANSPORT', 'parking',          'Parking',                        5, NULL),
    ('LISTING', 'TRANSPORT', 'ev-charging',      'EV charging',                    6, NULL),
    ('LISTING', 'TRANSPORT', 'travel-agencies',  'Travel agents & tour operators', 7, NULL),
    -- Events
    ('EVENT', 'EVENTS', 'meetup',         'Developer meetups',          7, NULL),
    ('EVENT', 'EVENTS', 'conference',     'Conferences',                8, NULL),
    ('EVENT', 'EVENTS', 'coding-contest', 'Coding contests',            9, NULL),
    ('EVENT', 'EVENTS', 'startup-event',  'Startup events',            10, NULL),
    ('EVENT', 'EVENTS', 'job-fair',       'Job fairs',                 11, NULL),
    ('EVENT', 'EVENTS', 'exhibition',     'Trade fairs & exhibitions', 12, NULL),
    ('EVENT', 'EVENTS', 'concert',        'Concerts & live music',     13, NULL),
    ('EVENT', 'EVENTS', 'comedy',         'Stand-up comedy',           14, NULL),
    ('EVENT', 'EVENTS', 'festival',       'Temple & food festivals',   15, NULL),
    ('EVENT', 'EVENTS', 'sports-event',   'Sports & running events',   16, NULL),
    ('EVENT', 'EVENTS', 'community',      'Community events',          17, NULL);

INSERT INTO cuisines (name, slug) VALUES
    ('Biryani',              'biryani'),
    ('Andhra',               'andhra'),
    ('Hyderabadi',           'hyderabadi'),
    ('Chinese',              'chinese'),
    ('Pan-Asian',            'pan-asian'),
    ('Japanese',             'japanese'),
    ('Thai',                 'thai'),
    ('Italian & pizza',      'italian-pizza'),
    ('Middle Eastern',       'middle-eastern'),
    ('Seafood',              'seafood'),
    ('Fast food',            'fast-food'),
    ('Barbecue',             'barbecue'),
    ('Healthy food',         'healthy');

-- -----------------------------------------------------------------------------
-- 2. Areas (neighbourhoods). Descriptions come from the research document.
--    No map pins: free sources disagree by kilometres for informal neighbourhood
--    boundaries, so the website opens a map search for the area name instead.
-- -----------------------------------------------------------------------------
CREATE TABLE areas (
    id           BIGINT       GENERATED ALWAYS AS IDENTITY,
    slug         VARCHAR(80)  NOT NULL,
    name         VARCHAR(80)  NOT NULL,
    description  VARCHAR(400) NOT NULL,
    sort_order   INTEGER      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_areas PRIMARY KEY (id),
    CONSTRAINT uq_areas_slug UNIQUE (slug),
    CONSTRAINT uq_areas_name UNIQUE (name),
    CONSTRAINT ck_areas_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT ck_areas_name CHECK (char_length(btrim(name)) >= 2)
);

CREATE TRIGGER trg_areas_updated_at BEFORE UPDATE ON areas
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

INSERT INTO areas (slug, name, sort_order, description) VALUES
    ('gandhipuram', 'Gandhipuram', 1,
     'Central commercial and transport hub: bus stands, Cross Cut Road clothing, 100 Feet Road retail, hotels, restaurants, bakeries, coaching centres, mobile and electronics shops and cinemas.'),
    ('town-hall', 'Town Hall', 2,
     'The traditional commercial core: Big Bazaar Street, Oppanakara Street, Raja Street, textile and wholesale shopping, jewellery, food lanes, Koniamman Temple and access to Ukkadam.'),
    ('rs-puram', 'R.S. Puram', 3,
     'Retail, cafes, boutiques, restaurants, gyms, the Gass Forest Museum, lifestyle shopping and residential streets. D.B. Road and E. Arokiasamy Road are its best-known streets.'),
    ('race-course', 'Race Course', 4,
     'Hotels, upscale restaurants, restobars, cafes, the walking track, clinics, fitness and event spaces. Good for premium dining and business stays.'),
    ('peelamedu', 'Peelamedu', 5,
     'Education, healthcare, malls and the airport-side corridor: Avinashi Road retail, colleges, hospitals, restaurants, cafes and IT offices.'),
    ('saibaba-colony', 'Saibaba Colony', 6,
     'Residential and dining hub around NSR Road and Bharathi Park, with bakeries, restaurants, cafes, gyms, schools and neighbourhood services.'),
    ('saravanampatti', 'Saravanampatti', 7,
     'IT and education corridor: technology parks, colleges, hostels, restaurants, gyms, retail and Prozone Mall.'),
    ('ganapathy', 'Ganapathy', 8,
     'Industrial and residential hub: workshops, engineering businesses, local retail, restaurants, schools, clinics and access to Prozone Mall.'),
    ('singanallur', 'Singanallur', 9,
     'Transport, lake, residential, industrial and retail area: Singanallur Bus Stand, the lake, schools, hospitals and neighbourhood food.'),
    ('ukkadam', 'Ukkadam', 10,
     'Southern transport and market hub: Ukkadam Bus Stand, Periyakulam lake, and the food and markets of Town Hall and Kottaimedu.'),
    ('podanur', 'Podanur', 11,
     'Railway and residential area around Podanur Junction, with local shopping, schools, services and southern city connections.'),
    ('vadavalli', 'Vadavalli', 12,
     'Residential and education corridor towards Marudhamalai: colleges, restaurants, cafes, local shopping and the western nature routes.'),
    ('kavundampalayam', 'Kavundampalayam', 13,
     'Northern residential and commercial corridor on Mettupalayam Road: biryani houses, schools, retail, hospitals and gyms.'),
    ('thudiyalur', 'Thudiyalur', 14,
     'Northern growth area with schools, colleges, residential layouts, hospitals and road links to Mettupalayam.'),
    ('neelambur', 'Neelambur', 15,
     'Airport and Avinashi Road side: luxury hotels, logistics, event venues, manufacturing and highway businesses.'),
    ('kalapatti', 'Kalapatti', 16,
     'Airport-side technology and residential corridor: IT parks, hotels, restaurants, warehouses, gyms and new housing.'),
    ('hopes', 'Hopes', 17,
     'Education, food and retail zone near Nava India: colleges, coaching centres, mess restaurants, cafes and Avinashi Road connections.'),
    ('lakshmi-mills', 'Lakshmi Mills', 18,
     'Commercial and dining cluster near Nava India: offices, shopping, restaurants, cafes, hotels and bus connections.'),
    ('gopalapuram', 'Gopalapuram', 19,
     'Railway station side of the centre: hospitals, hotels, restaurants, churches, offices and transport.'),
    ('ramanathapuram', 'Ramanathapuram', 20,
     'Residential and commercial district on Trichy Road: restaurants, schools, clinics and supermarkets.'),
    ('sivananda-colony', 'Sivananda Colony', 21,
     'Residential area with a cluster of cafes and restaurants, local shops, clinics, schools and everyday services.'),
    ('kovaipudur', 'Kovaipudur', 22,
     'Residential township at the foothills: schools, colleges, fitness, supermarkets, neighbourhood restaurants and nature nearby.'),
    ('kuniyamuthur-sundarapuram', 'Kuniyamuthur & Sundarapuram', 23,
     'Southern residential and industrial belts with local shopping, schools, colleges, services and restaurants.'),
    ('selvapuram', 'Selvapuram', 24,
     'Residential and commercial area with local restaurants, shops, schools, clinics and access to the western and southern routes.');

-- -----------------------------------------------------------------------------
-- 3. Places: optional map pin, city or district, area page, verification levels
-- -----------------------------------------------------------------------------
ALTER TABLE places ALTER COLUMN latitude DROP NOT NULL;
ALTER TABLE places ALTER COLUMN longitude DROP NOT NULL;
-- Both or neither: half a map pin is a bug.
ALTER TABLE places ADD CONSTRAINT ck_places_coordinates_pair CHECK ((latitude IS NULL) = (longitude IS NULL));

-- CITY = inside Coimbatore; DISTRICT = a day trip (Pollachi, Valparai, Anaikatti ...).
ALTER TABLE places ADD COLUMN scope VARCHAR(10) NOT NULL DEFAULT 'CITY';
ALTER TABLE places ADD CONSTRAINT ck_places_scope CHECK (scope IN ('CITY', 'DISTRICT'));

-- The area page this place appears on. "area" (text) stays: it is what the card
-- shows, e.g. "R.S. Puram and other branches".
ALTER TABLE places ADD COLUMN area_id BIGINT;
ALTER TABLE places ADD CONSTRAINT fk_places_area FOREIGN KEY (area_id)
    REFERENCES areas (id) ON DELETE SET NULL;
CREATE INDEX ix_places_area_status ON places (area_id, status);

-- NULL = no closure known. Closed places stay listed (people search for them),
-- with a clear label.
ALTER TABLE places ADD COLUMN closure VARCHAR(30);
ALTER TABLE places ADD CONSTRAINT ck_places_closure
    CHECK (closure IN ('TEMPORARILY_CLOSED', 'PERMANENTLY_CLOSED'));

-- NEEDS_VERIFICATION  a known name or lead; details not confirmed
-- PLATFORM_CONFIRMED  seen as an active listing on a booking, delivery or event
--                     platform on a known date
-- VERIFIED            checked against the official website or contact
ALTER TABLE places DROP CONSTRAINT ck_places_verified_needs_source;
ALTER TABLE places DROP CONSTRAINT ck_places_verification_status;
UPDATE places SET verification_status = 'NEEDS_VERIFICATION' WHERE verification_status = 'UNVERIFIED';
ALTER TABLE places ALTER COLUMN verification_status SET DEFAULT 'NEEDS_VERIFICATION';
ALTER TABLE places ADD CONSTRAINT ck_places_verification_status
    CHECK (verification_status IN ('NEEDS_VERIFICATION', 'PLATFORM_CONFIRMED', 'VERIFIED'));
ALTER TABLE places ADD CONSTRAINT ck_places_checked_needs_source
    CHECK (verification_status = 'NEEDS_VERIFICATION'
           OR (source IS NOT NULL AND last_verified_at IS NOT NULL));
-- "Verified" includes the exact location.
ALTER TABLE places ADD CONSTRAINT ck_places_verified_needs_pin
    CHECK (verification_status <> 'VERIFIED' OR latitude IS NOT NULL);

ALTER TABLE places DROP CONSTRAINT ck_places_type;
ALTER TABLE places ADD CONSTRAINT ck_places_type
    CHECK (place_type IN ('DESTINATION', 'RESTAURANT', 'LISTING'));

-- Hotels, colleges, hospitals, cinemas, sports venues, transport hubs, services.
-- No fields of their own yet; the table exists so that JOINED inheritance works
-- the same way for every kind of place.
CREATE TABLE listings (
    place_id    BIGINT      NOT NULL,
    place_type  VARCHAR(20) NOT NULL DEFAULT 'LISTING',

    CONSTRAINT pk_listings PRIMARY KEY (place_id),
    CONSTRAINT fk_listings_place FOREIGN KEY (place_id, place_type)
        REFERENCES places (id, place_type) ON DELETE CASCADE,
    CONSTRAINT ck_listings_type CHECK (place_type = 'LISTING')
);

-- -----------------------------------------------------------------------------
-- 4. Events, rebuilt. Most listings give dates only; times, organiser, mode and
--    venue stay empty until someone confirms them.
-- -----------------------------------------------------------------------------
ALTER TABLE user_submissions DROP CONSTRAINT fk_user_submissions_event;
DROP TABLE events;

CREATE TABLE events (
    id                     BIGINT        GENERATED ALWAYS AS IDENTITY,
    category_id            BIGINT        NOT NULL,
    category_kind          VARCHAR(20)   NOT NULL DEFAULT 'EVENT',
    title                  VARCHAR(150)  NOT NULL,
    slug                   VARCHAR(170)  NOT NULL,
    summary                VARCHAR(250)  NOT NULL,
    description            VARCHAR(5000),
    organizer_name         VARCHAR(150),
    organizer_url          VARCHAR(500),
    -- NULL = not known yet.
    mode                   VARCHAR(20),
    venue_name             VARCHAR(150),
    -- The venue's own page on this site, e.g. a college.
    venue_place_id         BIGINT,
    area_id                BIGINT,
    start_date             DATE          NOT NULL,
    end_date               DATE          NOT NULL,
    -- Times in Coimbatore time. NULL = not announced.
    start_time             TIME,
    end_time               TIME,
    -- E.g. "Listings show both 10 and 13 February".
    date_note              VARCHAR(200),
    registration_url       VARCHAR(500),
    registration_deadline  DATE,
    -- E.g. "Free" or "Rs 500 per team". NULL = not known.
    price_note             VARCHAR(100),
    audience               VARCHAR(200),
    -- DRAFT and ARCHIVED are hidden; POSTPONED and CANCELLED stay visible with a label.
    status                 VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    verification_status    VARCHAR(20)   NOT NULL DEFAULT 'NEEDS_VERIFICATION',
    source_url             VARCHAR(500)  NOT NULL,
    last_checked_at        TIMESTAMPTZ,
    search_vector          TSVECTOR GENERATED ALWAYS AS (
                               setweight(to_tsvector('english', coalesce(title, '')), 'A') ||
                               setweight(to_tsvector('english', coalesce(organizer_name, '')), 'B') ||
                               setweight(to_tsvector('english', coalesce(venue_name, '')), 'B') ||
                               setweight(to_tsvector('english', coalesce(summary, '')), 'C') ||
                               setweight(to_tsvector('english', coalesce(description, '')), 'D')
                           ) STORED,
    created_by             BIGINT,
    version                INTEGER       NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT pk_events PRIMARY KEY (id),
    CONSTRAINT uq_events_slug UNIQUE (slug),
    CONSTRAINT fk_events_category FOREIGN KEY (category_id, category_kind)
        REFERENCES categories (id, kind),
    CONSTRAINT fk_events_venue_place FOREIGN KEY (venue_place_id)
        REFERENCES places (id) ON DELETE SET NULL,
    CONSTRAINT fk_events_area FOREIGN KEY (area_id)
        REFERENCES areas (id) ON DELETE SET NULL,
    CONSTRAINT fk_events_created_by FOREIGN KEY (created_by)
        REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT ck_events_category_kind CHECK (category_kind = 'EVENT'),
    CONSTRAINT ck_events_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT ck_events_title CHECK (char_length(btrim(title)) >= 3),
    CONSTRAINT ck_events_mode CHECK (mode IN ('IN_PERSON', 'ONLINE', 'HYBRID')),
    CONSTRAINT ck_events_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'POSTPONED', 'CANCELLED', 'ARCHIVED')),
    CONSTRAINT ck_events_verification_status
        CHECK (verification_status IN ('NEEDS_VERIFICATION', 'PLATFORM_CONFIRMED', 'VERIFIED')),
    CONSTRAINT ck_events_checked_needs_date
        CHECK (verification_status = 'NEEDS_VERIFICATION' OR last_checked_at IS NOT NULL),
    CONSTRAINT ck_events_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_events_end_time_needs_start CHECK (end_time IS NULL OR start_time IS NOT NULL),
    CONSTRAINT ck_events_times
        CHECK (start_date < end_date OR end_time IS NULL OR end_time >= start_time),
    CONSTRAINT ck_events_deadline
        CHECK (registration_deadline IS NULL OR registration_deadline <= end_date),
    CONSTRAINT ck_events_organizer_url CHECK (organizer_url ~ '^https?://\S+$'),
    CONSTRAINT ck_events_registration_url CHECK (registration_url ~ '^https?://\S+$'),
    CONSTRAINT ck_events_source_url CHECK (source_url ~ '^https?://\S+$'),
    CONSTRAINT ck_events_version CHECK (version >= 0)
);

CREATE INDEX ix_events_status_dates   ON events (status, end_date, start_date);
CREATE INDEX ix_events_category_start ON events (category_id, start_date);
CREATE INDEX ix_events_search         ON events USING GIN (search_vector);
CREATE INDEX ix_events_title_trgm     ON events USING GIN (title gin_trgm_ops);

CREATE TRIGGER trg_events_updated_at BEFORE UPDATE ON events
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

ALTER TABLE user_submissions ADD CONSTRAINT fk_user_submissions_event FOREIGN KEY (target_event_id)
    REFERENCES events (id) ON DELETE CASCADE;

-- -----------------------------------------------------------------------------
-- 5. "Suggest an edit / Add a listing": one more submission type for any kind
--    of listing (hotel, college, hospital ...).
-- -----------------------------------------------------------------------------
ALTER TABLE user_submissions DROP CONSTRAINT ck_user_submissions_type;
ALTER TABLE user_submissions ADD CONSTRAINT ck_user_submissions_type CHECK (submission_type IN (
    'NEW_DESTINATION', 'NEW_RESTAURANT', 'NEW_EVENT', 'NEW_LISTING', 'PLACE_CORRECTION', 'EVENT_CORRECTION'));
