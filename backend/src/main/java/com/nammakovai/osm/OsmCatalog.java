package com.nammakovai.osm;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.nammakovai.place.VegType;

/**
 * Decides which of our categories an OpenStreetMap element belongs to, using its tags
 * (amenity=bank, shop=bakery, ...) and, where the tag alone is too broad, its name
 * ("... College of Engineering"). Anything unclear is left out rather than guessed:
 * a missing place is better than a hospital filed under schools.
 */
final class OsmCatalog {

    /**
     * @param category our category slug
     * @param label    a short, true description: "Bank", "Temple", "Fast food"
     * @param cuisines our cuisine slugs (food places only)
     * @param vegType  PURE_VEG only when the map says so; null = not known
     */
    record Match(String category, String label, Set<String> cuisines, VegType vegType) {

        Match {
            cuisines = Set.copyOf(cuisines);
        }

        static Match of(String category, String label) {
            return new Match(category, label, Set.of(), null);
        }
    }

    /** Tag = value pairs that need no further thought. */
    private static final Map<String, Match> SIMPLE = Map.ofEntries(
            simple("amenity=school", "schools", "School"),
            simple("amenity=university", "universities", "University"),
            simple("amenity=dentist", "dental", "Dental clinic"),
            simple("amenity=pharmacy", "pharmacies", "Pharmacy"),
            simple("amenity=blood_bank", "blood-banks", "Blood bank"),
            simple("amenity=veterinary", "veterinary", "Vet clinic"),
            simple("amenity=bank", "banks", "Bank"),
            simple("amenity=atm", "banks", "ATM"),
            simple("amenity=police", "police-safety", "Police station"),
            simple("amenity=fire_station", "police-safety", "Fire station"),
            simple("amenity=post_office", "post-courier", "Post office"),
            simple("amenity=townhall", "government-offices", "Government office"),
            simple("amenity=courthouse", "legal", "Court"),
            simple("amenity=cinema", "cinemas", "Cinema"),
            simple("amenity=theatre", "halls", "Theatre"),
            simple("amenity=bus_station", "bus-stands", "Bus stand"),
            simple("amenity=fuel", "vehicle-services", "Fuel station"),
            simple("amenity=charging_station", "ev-charging", "EV charging point"),
            simple("amenity=marketplace", "markets", "Market"),
            simple("shop=mall", "malls", "Mall"),
            simple("shop=supermarket", "essentials", "Supermarket"),
            simple("shop=department_store", "essentials", "Department store"),
            simple("shop=clothes", "textiles", "Clothes shop"),
            simple("shop=jewelry", "jewellery", "Jewellery shop"),
            simple("shop=electronics", "electronics", "Electronics shop"),
            simple("shop=mobile_phone", "electronics", "Mobile phone shop"),
            simple("shop=books", "books-sports", "Bookshop"),
            simple("shop=sports", "books-sports", "Sports shop"),
            simple("shop=furniture", "home-furniture", "Furniture shop"),
            simple("shop=hardware", "home-furniture", "Hardware shop"),
            simple("shop=optician", "eye-care", "Optician"),
            simple("shop=pet", "pets", "Pet shop"),
            simple("shop=bicycle", "vehicle-services", "Bicycle shop"),
            simple("shop=car_repair", "vehicle-services", "Car repair"),
            simple("shop=motorcycle_repair", "vehicle-services", "Bike repair"),
            simple("tourism=guest_house", "homestays", "Guest house"),
            simple("tourism=apartment", "service-apartments", "Service apartment"),
            simple("tourism=motel", "budget-stays", "Motel"),
            simple("tourism=museum", "museums-culture", "Museum"),
            simple("tourism=gallery", "museums-culture", "Art gallery"),
            simple("tourism=zoo", "tourist-attractions", "Zoo"),
            simple("tourism=theme_park", "theme-parks", "Theme park"),
            simple("leisure=park", "parks-nature", "Park"),
            simple("leisure=garden", "parks-nature", "Garden"),
            simple("leisure=stadium", "stadiums", "Stadium"),
            simple("leisure=swimming_pool", "swimming", "Swimming pool"),
            simple("railway=station", "railway-stations", "Railway station"),
            simple("railway=halt", "railway-stations", "Railway station"),
            simple("aeroway=aerodrome", "airport", "Airport"),
            simple("office=government", "government-offices", "Government office"),
            simple("office=courier", "post-courier", "Courier office"));

    /** Categories the special rules below can return, for the test that checks they all exist. */
    private static final Set<String> SPECIAL = Set.of(
            "restaurant", "mess", "quick-service", "local-food-spot", "cafe", "tea-juice", "food-court", "desserts",
            "restobar", "bakery", "temples", "worship", "engineering-colleges", "arts-science-colleges",
            "medical-colleges", "law-colleges", "polytechnics", "agri-vet", "hospitals", "clinics",
            "government-hospitals", "eye-care", "dental", "maternity", "children-clinics", "orthopaedic-clinics",
            "physiotherapy", "diagnostics", "skin-clinics", "mental-health", "specialty-hospitals", "weddings",
            "halls", "premium-hotels", "mid-range-hotels", "budget-stays", "hostels", "gyms", "yoga", "turfs",
            "badminton", "swimming", "courts", "athletics", "martial-arts", "stadiums");

    /** The kinds of tag that say what a place is, in the order we look at them. */
    private static final List<String> KEYS = List.of("amenity", "shop", "tourism", "leisure", "railway", "aeroway",
            "office");

    private static final Map<String, String> CUISINES = Map.ofEntries(
            Map.entry("regional", "south-indian"), Map.entry("south_indian", "south-indian"),
            Map.entry("tamil", "south-indian"), Map.entry("north_indian", "north-indian"),
            Map.entry("punjabi", "north-indian"), Map.entry("chettinad", "chettinad"),
            Map.entry("kerala", "kerala"), Map.entry("andhra", "andhra"), Map.entry("hyderabadi", "hyderabadi"),
            Map.entry("biryani", "biryani"), Map.entry("chinese", "chinese"),
            Map.entry("indo_chinese", "indo-chinese"), Map.entry("asian", "pan-asian"),
            Map.entry("japanese", "japanese"), Map.entry("sushi", "japanese"), Map.entry("thai", "thai"),
            Map.entry("pizza", "italian-pizza"), Map.entry("italian", "italian-pizza"),
            Map.entry("arab", "middle-eastern"), Map.entry("lebanese", "middle-eastern"),
            Map.entry("shawarma", "middle-eastern"), Map.entry("middle_eastern", "middle-eastern"),
            Map.entry("turkish", "middle-eastern"), Map.entry("seafood", "seafood"), Map.entry("fish", "seafood"),
            Map.entry("burger", "fast-food"), Map.entry("chicken", "fast-food"),
            Map.entry("fried_chicken", "fast-food"), Map.entry("sandwich", "fast-food"),
            Map.entry("fast_food", "fast-food"), Map.entry("barbecue", "barbecue"), Map.entry("grill", "barbecue"),
            Map.entry("continental", "continental"), Map.entry("international", "continental"),
            Map.entry("american", "continental"), Map.entry("cake", "bakery-desserts"),
            Map.entry("dessert", "bakery-desserts"), Map.entry("ice_cream", "bakery-desserts"),
            Map.entry("bakery", "bakery-desserts"), Map.entry("donut", "bakery-desserts"),
            Map.entry("coffee_shop", "beverages"), Map.entry("tea", "beverages"), Map.entry("juice", "beverages"),
            Map.entry("bubble_tea", "beverages"), Map.entry("healthy", "healthy"), Map.entry("salad", "healthy"));

    private static final Pattern MESS = word("mess");
    private static final Pattern TEA_OR_JUICE = word("tea|chai|juice|juices|tea stall|tea shop");
    private static final Pattern BIRYANI = word("biryani|biriyani|briyani");
    /** "Hotel" often means a restaurant here, and some people tag it that way on the map. */
    private static final Pattern EATING_PLACE = word("restaurant|biryani|biriyani|briyani|mess|dhaba|canteen|veg|tiffin");
    private static final Pattern HAS_ROOMS = word("lodge|lodging|residency|rooms?|inn|stay|suites?|guest house");
    private static final Pattern PURE_VEG = Pattern.compile("pure\\s*veg", Pattern.CASE_INSENSITIVE);
    private static final Pattern WEDDING = word("mahal|mandapam|kalyana mandapam|marriage|wedding|convention");
    private static final Pattern TURF = word("turf|arena|futsal|box cricket");
    private static final Pattern YOGA = word("yoga");
    /** Hostel blocks inside a campus are not places anyone can book. */
    private static final Pattern CAMPUS = word("block|wing|college|university|institute|campus");

    private static final List<Rule> COLLEGES = List.of(
            new Rule(word("polytechnic|iti|industrial training"), "polytechnics", "Polytechnic"),
            new Rule(word("medical|nursing|pharmacy|dental|physiotherapy|paramedical|allied health|health sciences"
                    + "|ayurveda|ayurvedic|siddha|homoeopathy|homoeopathic|homeopathic"), "medical-colleges",
                    "Medical college"),
            new Rule(word("law"), "law-colleges", "Law college"),
            new Rule(word("agriculture|agricultural|veterinary|horticulture|forestry|forest"), "agri-vet", "College"),
            new Rule(word("engineering|technology|tech"), "engineering-colleges", "Engineering college"),
            new Rule(word("college|arts|science|commerce|management|business school"), "arts-science-colleges",
                    "College"));

    /** Hospitals and clinics whose name says what they specialise in. First match wins. */
    private static final List<Rule> HEALTH = List.of(
            new Rule(word("govt|government|esi|e\\.s\\.i|primary health|phc|urban health|corporation"),
                    "government-hospitals", null),
            new Rule(word("eye|netra|nethra|vision"), "eye-care", null),
            new Rule(word("dental|dentist|teeth|tooth"), "dental", null),
            new Rule(word("maternity|women|fertility|ivf|mother"), "maternity", null),
            new Rule(word("child|children|kids|paediatric|pediatric"), "children-clinics", null),
            new Rule(word("ortho|orthopaedic|orthopedic|bone|joint|spine"), "orthopaedic-clinics", null),
            new Rule(word("physio|physiotherapy|rehab|rehabilitation"), "physiotherapy", null),
            new Rule(word("scan|scans|diagnostic|diagnostics|lab|labs|laboratory|imaging"), "diagnostics", null),
            new Rule(word("skin|derma|dermatology|hair"), "skin-clinics", null),
            new Rule(word("psychiatry|psychiatric|mental|deaddiction|de-addiction|counselling"), "mental-health",
                    null),
            new Rule(word("cancer|oncology|cardiac|heart|kidney|neuro|ent|diabetes|diabetic|ayurveda|ayurvedic"
                    + "|siddha|homoeo|homeo|cardiology|gastro|urology|cardio"), "specialty-hospitals", null));

    private static final List<Rule> SPORTS = List.of(
            new Rule(Pattern.compile("badminton"), "badminton", "Badminton court"),
            new Rule(Pattern.compile("swimming"), "swimming", "Swimming pool"),
            new Rule(Pattern.compile("tennis|basketball|volleyball|table_tennis"), "courts", "Sports courts"),
            new Rule(Pattern.compile("soccer|cricket|futsal"), "turfs", "Turf"),
            new Rule(Pattern.compile("skating|athletics"), "athletics", "Skating and athletics"),
            new Rule(Pattern.compile("karate|taekwondo|martial_arts|judo|boxing|kickboxing"), "martial-arts",
                    "Martial arts centre"),
            new Rule(Pattern.compile("yoga"), "yoga", "Yoga centre"),
            new Rule(Pattern.compile("fitness|gym"), "gyms", "Gym"));

    private OsmCatalog() {
    }

    /** Every category slug this class can return. A test checks each one exists in the database. */
    static Set<String> categorySlugs() {
        return Stream.concat(SIMPLE.values().stream().map(Match::category), SPECIAL.stream())
                .collect(Collectors.toUnmodifiableSet());
    }

    static Optional<Match> classify(Map<String, String> tags) {
        String name = (tags.getOrDefault("name:en", "") + " " + tags.getOrDefault("name", "")).toLowerCase(Locale.ROOT);
        for (String key : KEYS) {
            String value = tags.get(key);
            if (value == null) {
                continue;
            }
            Match simple = SIMPLE.get(key + "=" + value);
            if (simple != null) {
                return Optional.of(simple);
            }
            Match special = special(key, value, name, tags);
            if (special != null) {
                return Optional.of(special);
            }
            return Optional.empty(); // the first type tag decides; a second one would only be a guess
        }
        return Optional.empty();
    }

    private static Match special(String key, String value, String name, Map<String, String> tags) {
        return switch (key + "=" + value) {
            case "amenity=restaurant" -> food(MESS.matcher(name).find() ? "mess" : "restaurant", "Restaurant",
                    name, tags);
            case "amenity=fast_food" -> food(isBrand(tags) ? "quick-service" : "local-food-spot", "Fast food place",
                    name, tags);
            case "amenity=cafe" -> TEA_OR_JUICE.matcher(name).find()
                    ? food("tea-juice", "Tea and juice shop", name, tags)
                    : food("cafe", "Cafe", name, tags);
            case "amenity=food_court" -> food("food-court", "Food court", name, tags);
            case "amenity=ice_cream" -> food("desserts", "Ice cream shop", name, tags);
            case "amenity=bar", "amenity=pub" -> food("restobar", "Bar", name, tags);
            case "shop=bakery" -> food("bakery", "Bakery", name, tags);
            case "shop=confectionery" -> food("bakery", "Sweet shop", name, tags);
            case "amenity=place_of_worship" -> worship(tags.get("religion"));
            case "amenity=college" -> byName(COLLEGES, name, null, null);
            case "amenity=hospital" -> byName(HEALTH, name, "hospitals", "Hospital");
            case "amenity=clinic" -> byName(HEALTH, name, "clinics", "Clinic");
            case "amenity=doctors" -> byName(HEALTH, name, "clinics", "Doctor's clinic");
            case "amenity=community_centre", "amenity=events_venue" -> WEDDING.matcher(name).find()
                    ? Match.of("weddings", "Wedding hall")
                    : Match.of("halls", "Community hall");
            case "tourism=hotel" -> !tags.containsKey("stars") && EATING_PLACE.matcher(name).find()
                    && !HAS_ROOMS.matcher(name).find()
                    ? food(MESS.matcher(name).find() ? "mess" : "restaurant", "Restaurant", name, tags)
                    : hotel(tags.get("stars"));
            case "tourism=hostel" -> CAMPUS.matcher(name).find() ? null : Match.of("hostels", "Hostel");
            case "leisure=fitness_centre" -> YOGA.matcher(name).find()
                    ? Match.of("yoga", "Yoga centre")
                    : Match.of("gyms", "Gym");
            case "leisure=sports_centre" -> sport(tags.get("sport"));
            case "leisure=pitch" -> TURF.matcher(name).find() ? Match.of("turfs", "Turf") : null;
            default -> null; // e.g. tourism=attraction or natural=water: too broad to file anywhere
        };
    }

    private static Match food(String category, String label, String name, Map<String, String> tags) {
        Set<String> cuisines = new LinkedHashSet<>();
        for (String part : tags.getOrDefault("cuisine", "").toLowerCase(Locale.ROOT).split(";")) {
            String ours = CUISINES.get(part.strip());
            if (ours != null) {
                cuisines.add(ours);
            }
        }
        if (BIRYANI.matcher(name).find()) {
            cuisines.add("biryani");
        }
        boolean pureVeg = "only".equals(tags.get("diet:vegetarian")) || PURE_VEG.matcher(name).find();
        return new Match(category, label, cuisines, pureVeg ? VegType.PURE_VEG : null);
    }

    private static Match worship(String religion) {
        if (religion == null) {
            return null;
        }
        return switch (religion) {
            case "hindu" -> Match.of("temples", "Temple");
            case "jain" -> Match.of("temples", "Jain temple");
            case "christian" -> Match.of("worship", "Church");
            case "muslim" -> Match.of("worship", "Mosque");
            case "sikh" -> Match.of("worship", "Gurudwara");
            default -> null;
        };
    }

    private static Match hotel(String stars) {
        int count = stars != null && !stars.isEmpty() && Character.isDigit(stars.charAt(0)) ? stars.charAt(0) - '0' : 0;
        if (count >= 4) {
            return Match.of("premium-hotels", "Hotel");
        }
        return Match.of(count == 3 ? "mid-range-hotels" : "budget-stays", "Hotel");
    }

    private static Match sport(String sport) {
        String value = sport == null ? "" : sport.toLowerCase(Locale.ROOT);
        for (Rule rule : SPORTS) {
            if (rule.pattern().matcher(value).find()) {
                return Match.of(rule.category(), rule.label());
            }
        }
        return Match.of("stadiums", "Sports centre");
    }

    /** The first rule whose words appear in the name; otherwise the fallback (null = leave it out). */
    private static Match byName(List<Rule> rules, String name, String fallback, String label) {
        for (Rule rule : rules) {
            if (rule.pattern().matcher(name).find()) {
                return Match.of(rule.category(), rule.label() != null ? rule.label() : label);
            }
        }
        return fallback == null ? null : Match.of(fallback, label);
    }

    static boolean isBrand(Map<String, String> tags) {
        return tags.containsKey("brand") || tags.containsKey("brand:wikidata");
    }

    private static Map.Entry<String, Match> simple(String tag, String category, String label) {
        return Map.entry(tag, Match.of(category, label));
    }

    /** Whole words only, so "law" does not match "Lawrence" and "ent" does not match "Central". */
    private static Pattern word(String alternatives) {
        return Pattern.compile("\\b(" + alternatives + ")\\b", Pattern.CASE_INSENSITIVE);
    }

    private record Rule(Pattern pattern, String category, String label) {
    }
}
