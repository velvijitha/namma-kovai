package com.nammakovai.osm;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.nammakovai.category.CategoryKind;
import com.nammakovai.common.validation.Texts;
import com.nammakovai.osm.OsmSyncRun.PlaceRef;
import com.nammakovai.osm.OsmSyncRun.Status;
import com.nammakovai.osm.OsmSyncRun.Trigger;
import com.nammakovai.place.AdminPlaceService;
import com.nammakovai.place.Scope;
import com.nammakovai.place.Slugs;
import com.nammakovai.place.VerificationStatus;
import com.nammakovai.place.dto.AdminPlaceResponse;
import com.nammakovai.place.dto.DestinationRequest;
import com.nammakovai.place.dto.ListingRequest;
import com.nammakovai.place.dto.PlaceDetails;
import com.nammakovai.place.dto.RestaurantRequest;

import jakarta.validation.Validator;
import tools.jackson.databind.json.JsonMapper;

/**
 * Keeps the directory in step with OpenStreetMap, once a week and whenever an admin asks.
 *
 * <p>Each run asks for every named place around Coimbatore and compares the answer with
 * our database:
 * <ul>
 * <li>A place we do not have yet is added, labelled "Needs verification", with its map
 * entry as the source. Only facts the map has: name, type, pin, street and website.
 * Never phone numbers or opening hours (see docs/CONTENT.md).</li>
 * <li>A place with the same name right next to one we already list is left out, so a
 * branch is not added twice.</li>
 * <li>A place we took from the map earlier and that has gone from it is only REPORTED,
 * never archived: it may have closed, or someone may just have edited the map.</li>
 * </ul>
 * Nothing that an admin changed is overwritten, and an archived place is never brought back.
 */
@Service
public class OsmSyncService {

    private static final Logger log = LoggerFactory.getLogger(OsmSyncService.class);

    static final String MAP_PAGE = "https://www.openstreetmap.org/";
    /**
     * Closer than this, two places with the same name are the same place. Branches of a
     * chain (State Bank, KFC) can be a few streets apart; a one-of-a-kind place (a college,
     * a police station) is often drawn twice on the map, with pins far apart on its campus.
     */
    private static final double SAME_BRANCH_KM = 0.3;
    private static final double SAME_PLACE_KM = 1.0;
    /** Two map entries with one name further apart than this are two branches of a chain. */
    private static final double OTHER_BRANCH_KM = 1.0;
    /** A new place takes the area name of the nearest place from the map, if it is this close. */
    private static final double AREA_KM = 2.0;
    private static final String NO_AREA = "Coimbatore outskirts";
    private static final int LIST_LIMIT = 200;
    /** A run that finds more than this share of our map places gone has an incomplete answer. */
    private static final double MOST_THAT_CAN_GO = 0.2;
    /** Words a chain uses in some names but not others: "Domino's" and "Domino's Pizza". */
    private static final Pattern NAME_TAIL = Pattern.compile("(pizza|coffee|cafe|restaurants?|bakery|sweets)+$");
    /** Short codes in brackets: "(KCT)", "(E3)". Not "(City Centre)", which names a branch. */
    private static final Pattern NAME_CODE = Pattern.compile("\\([A-Z0-9]{1,8}\\)");
    /** Whole words that some people write and others leave out, once the name is in-this-form. */
    private static final Pattern NAME_FILLER = Pattern.compile("(?<![a-z0-9])(and|the)(?![a-z0-9])|(?<=.)-coimbatore$");
    private static final Pattern PLAIN_TEXT = Pattern.compile("[\\x20-\\x7e]{5,150}");
    private static final Pattern WEB_ADDRESS = Pattern.compile("https?://\\S{3,480}");
    /** Advertising put on the map: "Best ... hospital in Sonipat", links, "|" lists of keywords. */
    private static final Pattern SPAM = Pattern.compile("[|]|https?:|www\\.|\\bnear me\\b|\\bbest\\b.*\\bin\\b",
            Pattern.CASE_INSENSITIVE);
    /** A name made only of these words says what a place is, not which one it is. */
    private static final Set<String> GENERIC_WORDS = Set.of("a", "the", "and", "of", "restaurant", "restaurants",
            "restaurent", "restarunt", "restaraunt", "restuarant", "resturant", "hotel", "bakery", "bakes", "bakers",
            "sweets", "sweet", "shop", "shops", "stall", "store", "stores", "departmental", "department", "textiles",
            "textile", "koil", "kovil", "temple", "church", "mosque", "masjid", "canteen", "mess", "tea", "coffee",
            "juice", "cafe", "food", "court", "entrance", "gate", "main", "exit", "block", "atm", "bank", "boys",
            "girls", "ladies", "gents", "hostel", "kids", "park", "clinic", "hospital", "pharmacy", "medical",
            "medicals", "school", "college", "hall", "office", "post", "police", "station", "bus", "stand", "toilet",
            "parking", "building", "ground", "playground");

    /**
     * Who the job acts as. AdminPlaceService only works for admins, and the audit log
     * records "the system" (no user id) for anything not done with a real login.
     */
    private static final Authentication SYSTEM = UsernamePasswordAuthenticationToken.authenticated(
            "osm-sync", null, AuthorityUtils.createAuthorityList("ROLE_ADMIN"));

    private final OverpassClient overpass;
    private final AdminPlaceService places;
    private final JdbcClient jdbc;
    private final TransactionTemplate transactions;
    private final Validator validator;
    private final JsonMapper json;
    private final OsmSyncProperties properties;
    /** One run at a time. The backend runs as one instance, so a flag in memory is enough. */
    private final AtomicBoolean running = new AtomicBoolean();

    public OsmSyncService(OverpassClient overpass, AdminPlaceService places, JdbcClient jdbc,
            PlatformTransactionManager transactionManager, Validator validator, JsonMapper json,
            OsmSyncProperties properties) {
        this.overpass = overpass;
        this.places = places;
        this.jdbc = jdbc;
        this.transactions = new TransactionTemplate(transactionManager);
        this.validator = validator;
        this.json = json;
        this.properties = properties;
    }

    /** Sunday 4 a.m. by default (app.osm-sync.cron). "-" switches the schedule off. */
    @Scheduled(cron = "${app.osm-sync.cron:-}", zone = "Asia/Kolkata")
    public void weekly() {
        if (!start(Trigger.SCHEDULE, null)) {
            log.warn("Weekly OpenStreetMap check skipped: the previous one is still running");
        }
    }

    /**
     * Starts a run in the background, because asking the map and adding hundreds of places
     * takes minutes. The result appears in {@link #recentRuns()}.
     *
     * @return false when a run is already going on
     */
    public boolean start(Trigger trigger, Long requestedBy) {
        if (!running.compareAndSet(false, true)) {
            return false;
        }
        Thread.ofVirtual().name("osm-sync").start(() -> {
            try {
                run(trigger, requestedBy);
            } catch (RuntimeException e) {
                log.error("The OpenStreetMap check stopped with an error", e);
            } finally {
                running.set(false);
            }
        });
        return true;
    }

    /** The last 10 runs, newest first. */
    public List<OsmSyncRun> recentRuns() {
        return jdbc.sql("SELECT * FROM osm_sync_runs ORDER BY id DESC LIMIT 10").query(this::toRun).list();
    }

    OsmSyncRun run(Trigger trigger, Long requestedBy) {
        Instant started = Instant.now();
        OsmSnapshot snapshot;
        try {
            snapshot = fetchWithOneRetry();
        } catch (OsmUnavailableException e) {
            log.warn("OpenStreetMap check failed: {}", e.getMessage());
            Outcome outcome = new Outcome(trigger, requestedBy, started, null, 0);
            return save(outcome.fail(e.getMessage()));
        }
        return apply(snapshot, trigger, requestedBy, started);
    }

    /** Compares one answer with the database and makes the changes. Tests call this directly. */
    OsmSyncRun apply(OsmSnapshot snapshot, Trigger trigger, Long requestedBy, Instant started) {
        SecurityContext before = SecurityContextHolder.getContext();
        SecurityContext system = SecurityContextHolder.createEmptyContext();
        system.setAuthentication(SYSTEM);
        SecurityContextHolder.setContext(system);
        try {
            return save(compare(snapshot, new Outcome(trigger, requestedBy, started, snapshot.mapDate(),
                    snapshot.elements().size())));
        } finally {
            SecurityContextHolder.setContext(before);
        }
    }

    private OsmSnapshot fetchWithOneRetry() {
        try {
            return overpass.fetch();
        } catch (OsmUnavailableException first) {
            log.info("OpenStreetMap is busy ({}). Trying once more in {}.", first.getMessage(), properties.retryPause());
            pause(properties.retryPause());
            return overpass.fetch();
        }
    }

    private Outcome compare(OsmSnapshot snapshot, Outcome outcome) {
        Known known = load();
        Map<String, OsmElement> answer = new LinkedHashMap<>();
        snapshot.elements().stream()
                .sorted(Comparator.comparing(OsmElement::url)) // nodes first: their pins are exact
                .forEach(element -> answer.putIfAbsent(element.url(), element));

        // 1. Places we took from the map earlier that the answer no longer has.
        List<Row> ours = known.places.stream().filter(Row::liveFromMap).toList();
        List<Row> gone = ours.stream().filter(row -> !answer.containsKey(row.source())).toList();
        if (ours.size() >= 20 && gone.size() > ours.size() * MOST_THAT_CAN_GO) {
            return outcome.fail(("The answer lacked %d of our %d places from OpenStreetMap. That looks like an "
                    + "incomplete answer rather than closures, so nothing was changed.").formatted(gone.size(),
                    ours.size()));
        }
        gone.forEach(row -> outcome.missing(row.ref()));

        // 2. Places that are new to us. A name found at several spots on the map is a chain.
        Map<String, List<OsmElement>> sameName = answer.values().stream()
                .collect(Collectors.groupingBy(element -> nameKey(rawName(element))));
        for (OsmElement element : answer.values()) {
            if (known.sources.contains(element.url())) {
                outcome.alreadyListed++;
                continue;
            }
            Optional<OsmCatalog.Match> match = OsmCatalog.classify(element.tags());
            String name = displayName(element, known);
            Category category = match.map(m -> known.categories.get(m.category())).orElse(null);
            if (match.isEmpty() || name == null || category == null || isUnhelpfulName(name, match.get().label())) {
                outcome.notSorted++;
                continue;
            }
            Area area = known.nearestArea(element.latitude(), element.longitude());
            boolean chain = OsmCatalog.isBrand(element.tags()) || sameName.get(nameKey(rawName(element))).stream()
                    .anyMatch(other -> km(element.latitude(), element.longitude(), other.latitude(),
                            other.longitude()) > OTHER_BRANCH_KM);
            if (known.isDuplicate(name, element, area, chain)) {
                outcome.duplicates++;
                continue;
            }
            add(element, name, match.get(), category, area, known, outcome);
        }
        return outcome.succeed();
    }

    private void add(OsmElement element, String name, OsmCatalog.Match match, Category category, Area area,
            Known known, Outcome outcome) {
        PlaceDetails details = new PlaceDetails(category.id(), name, shortDescription(match, area, known), null,
                address(element), area == null ? NO_AREA : area.name(), area == null ? null : area.id(),
                round(element.latitude()), round(element.longitude()), Scope.CITY, null, website(element),
                element.url(), VerificationStatus.NEEDS_VERIFICATION, null, null);
        Object request = switch (category.kind()) {
            case RESTAURANT -> new RestaurantRequest(null, details, null, match.vegType(),
                    known.cuisineIds(match.cuisines()), null);
            case DESTINATION -> new DestinationRequest(null, details, false, null, null);
            case LISTING -> new ListingRequest(null, details, null);
            case EVENT -> null;
        };
        if (request == null || !validator.validate(request).isEmpty()) {
            outcome.failed++;
            log.warn("Left out {} ({}): its details break our rules: {}", name, element.url(),
                    request == null ? "event category" : validator.validate(request));
            return;
        }
        try {
            AdminPlaceResponse created = transactions.execute(status -> {
                AdminPlaceResponse draft = switch (request) {
                    case RestaurantRequest restaurant -> places.createRestaurant(null, restaurant);
                    case DestinationRequest destination -> places.createDestination(null, destination);
                    case ListingRequest listing -> places.createListing(null, listing);
                    default -> throw new IllegalStateException("Unknown request " + request);
                };
                return properties.publishNew() ? places.publish(draft.id()) : draft;
            });
            outcome.added(new PlaceRef(created.id(), created.slug(), name, element.url()));
            known.remember(new Row(created.id(), created.slug(), name, element.url(), created.status().name(),
                    VerificationStatus.NEEDS_VERIFICATION.name(), details.latitude(), details.longitude(),
                    details.area(), details.areaId()));
        } catch (RuntimeException e) {
            outcome.failed++;
            log.warn("Could not add {} ({}): {}", name, element.url(), e.getMessage());
        }
    }

    // ---- What a new place says about itself ---------------------------------

    private static String rawName(OsmElement element) {
        String name = Texts.clean(element.tag("name:en") != null ? element.tag("name:en") : element.tag("name"));
        return name == null ? "" : name;
    }

    /** The English name, or the name; for a chain branch, the name we already use for that chain. */
    private static String displayName(OsmElement element, Known known) {
        String name = Texts.clean(rawName(element));
        if (name == null || name.length() > 120 || nameKey(name).isEmpty()) {
            return null; // empty, too long, or no English letters to make a web address from
        }
        if (OsmCatalog.isBrand(element.tags())) {
            for (String candidate : Stream.of(element.tag("brand:en"), element.tag("brand"), name)
                    .filter(Objects::nonNull).toList()) {
                String ours = known.chainNames.get(nameKey(candidate));
                if (ours != null) {
                    return ours; // so the place page can list it among the other branches
                }
            }
        }
        return name;
    }

    /**
     * "Koil", "Main Canteen", "Bank ATM" or a hardware shop called "Hardware Shop" tells a
     * reader nothing about which one it is. Adverts are not places either.
     *
     * @param label what the place is ("Hardware shop"): its words are generic here too
     */
    static boolean isUnhelpfulName(String name, String label) {
        if (SPAM.matcher(name).find()) {
            return true;
        }
        List<String> labelWords = words(label);
        return words(name).stream().allMatch(word -> GENERIC_WORDS.contains(word) || labelWords.contains(word));
    }

    private static List<String> words(String text) {
        return Arrays.stream(text.toLowerCase(java.util.Locale.ROOT).split("[^a-z0-9]+"))
                .filter(word -> !word.isEmpty()).toList();
    }

    /** "Restaurant in Ram Nagar. Serves Biryani and Chinese." Only what the map says. */
    private static String shortDescription(OsmCatalog.Match match, Area area, Known known) {
        String text = match.label() + (area == null ? " on the edge of Coimbatore." : " in " + area.name() + ".");
        List<String> cuisines = match.cuisines().stream().map(known.cuisineNames::get).filter(Objects::nonNull)
                .sorted().limit(3).toList();
        if (!cuisines.isEmpty()) {
            text += " Serves " + (cuisines.size() == 1 ? cuisines.getFirst()
                    : String.join(", ", cuisines.subList(0, cuisines.size() - 1)) + " and " + cuisines.getLast())
                    + ".";
        }
        return text;
    }

    private static String address(OsmElement element) {
        String street = Texts.clean(element.tag("addr:street"));
        if (street == null) {
            return null;
        }
        String number = Texts.clean(element.tag("addr:housenumber"));
        String line = (number == null ? "" : number + ", ") + street + ", Coimbatore";
        return PLAIN_TEXT.matcher(line).matches() ? line : null;
    }

    private static String website(OsmElement element) {
        String url = Texts.clean(element.tag("website") != null ? element.tag("website") : element.tag("contact:website"));
        return url != null && WEB_ADDRESS.matcher(url).matches() ? url : null;
    }

    /** Six decimals is about 10 cm: more would only be noise. */
    private static double round(double degrees) {
        return Math.round(degrees * 1_000_000) / 1_000_000.0;
    }

    /**
     * What two spellings of one name have in common. "Domino’s Pizza" and "Domino's" give the
     * same key, and so do "College of Arts & Science" and "College of Arts and Science", or
     * "Merlis Hotel" and "Merlis Hotel, Coimbatore".
     */
    static String nameKey(String name) {
        String simple = Slugs.simplify(NAME_CODE.matcher(name).replaceAll(" "));
        String key = NAME_FILLER.matcher(simple).replaceAll("").replace("-", "");
        if (key.isEmpty()) {
            key = Slugs.simplify(name).replace("-", "");
        }
        String shorter = NAME_TAIL.matcher(key).replaceFirst("");
        return shorter.isEmpty() ? key : shorter;
    }

    static double km(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.pow(Math.sin(dLon / 2), 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OsmUnavailableException("The wait before the retry was interrupted", e);
        }
    }

    // ---- What we already have ----------------------------------------------

    private Known load() {
        Known known = new Known();
        jdbc.sql("SELECT id, slug, kind FROM categories").query(rs -> {
            known.categories.put(rs.getString("slug"),
                    new Category(rs.getLong("id"), CategoryKind.valueOf(rs.getString("kind"))));
        });
        jdbc.sql("SELECT id, slug, name FROM cuisines").query(rs -> {
            known.cuisineIds.put(rs.getString("slug"), rs.getLong("id"));
            known.cuisineNames.put(rs.getString("slug"), rs.getString("name"));
        });
        jdbc.sql("""
                SELECT id, slug, name, source, status, verification_status, latitude, longitude, area, area_id
                FROM places ORDER BY id
                """)
                .query((rs, row) -> new Row(rs.getLong("id"), rs.getString("slug"), rs.getString("name"),
                        rs.getString("source"), rs.getString("status"), rs.getString("verification_status"),
                        rs.getObject("latitude", Double.class), rs.getObject("longitude", Double.class),
                        rs.getString("area"), rs.getObject("area_id", Long.class)))
                .list().forEach(known::remember);
        return known;
    }

    private record Category(long id, CategoryKind kind) {
    }

    private record Area(String name, Long id) {
    }

    private record Row(Long id, String slug, String name, String source, String status, String verification,
            Double latitude, Double longitude, String area, Long areaId) {

        boolean hasPin() {
            return latitude != null && longitude != null;
        }

        boolean fromMap() {
            return source != null && source.startsWith(MAP_PAGE);
        }

        /** Live, from the map, and inside the box we ask about: it should be in every answer. */
        boolean liveFromMap() {
            return "ACTIVE".equals(status) && fromMap() && hasPin()
                    && latitude >= 10.88 && latitude <= 11.16 && longitude >= 76.84 && longitude <= 77.10;
        }

        PlaceRef ref() {
            return new PlaceRef(id, slug, name, source);
        }
    }

    /** Everything in the database a run compares against, loaded once per run. */
    private static final class Known {

        final Map<String, Category> categories = new HashMap<>();
        final Map<String, Long> cuisineIds = new HashMap<>();
        final Map<String, String> cuisineNames = new HashMap<>();
        final List<Row> places = new ArrayList<>();
        final Set<String> sources = new HashSet<>();
        final Map<String, List<Row>> byName = new HashMap<>();
        /** The name each chain already has with us, by name key. */
        final Map<String, String> chainNames = new HashMap<>();
        /** Map places with a clean area name, to name the area of new ones. */
        final List<Row> areaGuides = new ArrayList<>();

        void remember(Row row) {
            places.add(row);
            if (row.source() != null) {
                sources.add(row.source());
            }
            String key = nameKey(row.name());
            byName.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
            chainNames.putIfAbsent(key, row.name());
            if (row.fromMap() && row.hasPin() && row.area() != null && !NO_AREA.equals(row.area())
                    && "ACTIVE".equals(row.status())) {
                areaGuides.add(row);
            }
        }

        Set<Long> cuisineIds(Set<String> slugs) {
            return slugs.stream().map(cuisineIds::get).filter(Objects::nonNull).collect(Collectors.toSet());
        }

        Area nearestArea(double latitude, double longitude) {
            Row nearest = null;
            double best = AREA_KM;
            for (Row guide : areaGuides) {
                double distance = km(latitude, longitude, guide.latitude(), guide.longitude());
                if (distance <= best) {
                    best = distance;
                    nearest = guide;
                }
            }
            return nearest == null ? null : new Area(nearest.area(), nearest.areaId());
        }

        /**
         * True when we already list a place of this name here (any status: an archived place
         * stays archived).
         *
         * <p>A listing without a map pin cannot be measured. It counts as this place when it
         * comes from an official branch list (we trust KFC's own list over the map), names the
         * same area, or when neither side is a chain: one "Gandhi Park" on the map and one in
         * our research are the same park.
         *
         * @param chain whether the map has this name at several spots, or marks it as a brand
         */
        boolean isDuplicate(String name, OsmElement element, Area area, boolean chain) {
            for (Row row : byName.getOrDefault(nameKey(name), List.of())) {
                if (row.hasPin()) {
                    double distance = km(element.latitude(), element.longitude(), row.latitude(), row.longitude());
                    if (distance <= (chain ? SAME_BRANCH_KM : SAME_PLACE_KM)) {
                        return true;
                    }
                } else if (!VerificationStatus.NEEDS_VERIFICATION.name().equals(row.verification())
                        || sameArea(row.area(), area == null ? null : area.name())
                        || !(chain || coversBranches(row.area()))) {
                    return true;
                }
            }
            return false;
        }

        /** Research entries like "Lotus Eye Hospital, Multiple branches" stand for a whole chain. */
        private static boolean coversBranches(String area) {
            return area != null && area.toLowerCase(java.util.Locale.ROOT).contains("branch");
        }

        private static boolean sameArea(String a, String b) {
            if (a == null || b == null) {
                return false;
            }
            String x = a.toLowerCase(java.util.Locale.ROOT);
            String y = b.toLowerCase(java.util.Locale.ROOT);
            return x.contains(y) || y.contains(x);
        }
    }

    // ---- The record of a run -----------------------------------------------

    private static final class Outcome {

        final Trigger trigger;
        final Long requestedBy;
        final Instant started;
        final Instant mapDate;
        final int elements;
        int alreadyListed;
        int duplicates;
        int notSorted;
        int failed;
        int added;
        final List<PlaceRef> addedPlaces = new ArrayList<>();
        final List<PlaceRef> missingPlaces = new ArrayList<>();
        Status status = Status.SUCCEEDED;
        String message;

        Outcome(Trigger trigger, Long requestedBy, Instant started, Instant mapDate, int elements) {
            this.trigger = trigger;
            this.requestedBy = requestedBy;
            this.started = started;
            this.mapDate = mapDate;
            this.elements = elements;
        }

        void added(PlaceRef place) {
            added++;
            if (addedPlaces.size() < LIST_LIMIT) {
                addedPlaces.add(place);
            }
        }

        void missing(PlaceRef place) {
            if (missingPlaces.size() < LIST_LIMIT) {
                missingPlaces.add(place);
            }
        }

        Outcome fail(String why) {
            status = Status.FAILED;
            message = why;
            addedPlaces.clear();
            missingPlaces.clear();
            return this;
        }

        Outcome succeed() {
            message = "Added %d new places. %d places we took from the map are not on it any more.".formatted(added,
                    missingPlaces.size());
            return this;
        }
    }

    private OsmSyncRun save(Outcome outcome) {
        Instant finished = Instant.now();
        String message = outcome.message == null || outcome.message.length() <= 500 ? outcome.message
                : outcome.message.substring(0, 497) + "...";
        Long id = jdbc.sql("""
                INSERT INTO osm_sync_runs (run_trigger, requested_by, status, started_at, finished_at, map_date,
                                           elements, added, already_listed, duplicates, not_sorted, failed,
                                           added_places, missing_places, message)
                VALUES (:trigger, :requestedBy, :status, :started, :finished, :mapDate,
                        :elements, :added, :alreadyListed, :duplicates, :notSorted, :failed,
                        CAST(:addedPlaces AS jsonb), CAST(:missingPlaces AS jsonb), :message)
                RETURNING id
                """)
                .param("trigger", outcome.trigger.name())
                .param("requestedBy", outcome.requestedBy)
                .param("status", outcome.status.name())
                .param("started", utc(outcome.started))
                .param("finished", utc(finished))
                .param("mapDate", utc(outcome.mapDate))
                .param("elements", outcome.elements)
                .param("added", outcome.added)
                .param("alreadyListed", outcome.alreadyListed)
                .param("duplicates", outcome.duplicates)
                .param("notSorted", outcome.notSorted)
                .param("failed", outcome.failed)
                .param("addedPlaces", json.writeValueAsString(outcome.addedPlaces))
                .param("missingPlaces", json.writeValueAsString(outcome.missingPlaces))
                .param("message", message)
                .query(Long.class).single();
        log.info("OpenStreetMap check {}: {}", outcome.status, message);
        return new OsmSyncRun(id, outcome.trigger, outcome.status, outcome.requestedBy, outcome.started, finished,
                outcome.mapDate, outcome.elements, outcome.added, outcome.alreadyListed, outcome.duplicates,
                outcome.notSorted, outcome.failed, List.copyOf(outcome.addedPlaces),
                List.copyOf(outcome.missingPlaces), message);
    }

    private OsmSyncRun toRun(ResultSet rs, int row) throws SQLException {
        return new OsmSyncRun(rs.getLong("id"), Trigger.valueOf(rs.getString("run_trigger")),
                Status.valueOf(rs.getString("status")), rs.getObject("requested_by", Long.class),
                instant(rs, "started_at"), instant(rs, "finished_at"), instant(rs, "map_date"), rs.getInt("elements"),
                rs.getInt("added"), rs.getInt("already_listed"), rs.getInt("duplicates"), rs.getInt("not_sorted"),
                rs.getInt("failed"), refs(rs.getString("added_places")), refs(rs.getString("missing_places")),
                rs.getString("message"));
    }

    private List<PlaceRef> refs(String text) {
        return Arrays.asList(json.readValue(text, PlaceRef[].class));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime time = rs.getObject(column, OffsetDateTime.class);
        return time == null ? null : time.toInstant();
    }

    private static OffsetDateTime utc(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }
}
