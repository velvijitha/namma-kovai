-- More kinds of shops. Until now SHOPPING only had malls and markets, so a saree shop, a
-- jeweller or a bookshop had nowhere to go. (Supermarkets stay in SERVICES, under "essentials".)
INSERT INTO categories (kind, section, slug, name, sort_order, description) VALUES
    ('DESTINATION', 'SHOPPING', 'textiles',       'Sarees & clothes',       3,
     'Silk saree shops, handlooms, cotton and everyday clothes.'),
    ('DESTINATION', 'SHOPPING', 'jewellery',      'Jewellery',              4, NULL),
    ('DESTINATION', 'SHOPPING', 'electronics',    'Electronics & mobiles',  5, NULL),
    ('DESTINATION', 'SHOPPING', 'books-sports',   'Books & sports gear',    6, NULL),
    ('DESTINATION', 'SHOPPING', 'home-furniture', 'Furniture & home',       7, NULL);
