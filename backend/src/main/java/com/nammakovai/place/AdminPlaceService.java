package com.nammakovai.place;

import com.nammakovai.area.Area;
import com.nammakovai.area.AreaRepository;
import com.nammakovai.audit.AuditAction;
import com.nammakovai.audit.AuditEntity;
import com.nammakovai.audit.AuditService;
import com.nammakovai.category.Category;
import com.nammakovai.category.CategoryRepository;
import com.nammakovai.category.Section;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.exception.ConflictException;
import com.nammakovai.common.exception.InvalidFieldException;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.common.validation.Texts;
import com.nammakovai.place.dto.AdminPlaceResponse;
import com.nammakovai.place.dto.AdminPlaceRow;
import com.nammakovai.place.dto.DestinationRequest;
import com.nammakovai.place.dto.ListingRequest;
import com.nammakovai.place.dto.OpeningHours;
import com.nammakovai.place.dto.PlaceDetails;
import com.nammakovai.place.dto.RestaurantRequest;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Everything administrators do with places. Each change also writes an audit entry in
 * the same transaction. @PreAuthorize is a second lock behind the /admin/** rule in
 * SecurityConfig: it still holds if someone calls this service from another address.
 */
@Service
@PreAuthorize("hasRole('ADMIN')")
@Transactional
public class AdminPlaceService {

    private final PlaceRepository places;
    private final DestinationRepository destinations;
    private final RestaurantRepository restaurants;
    private final ListingRepository listings;
    private final CategoryRepository categories;
    private final AreaRepository areas;
    private final CuisineRepository cuisines;
    private final Slugs slugs;
    private final AuditService audit;

    AdminPlaceService(PlaceRepository places, DestinationRepository destinations, RestaurantRepository restaurants,
            ListingRepository listings, CategoryRepository categories, AreaRepository areas, CuisineRepository cuisines,
            Slugs slugs, AuditService audit) {
        this.places = places;
        this.destinations = destinations;
        this.restaurants = restaurants;
        this.listings = listings;
        this.categories = categories;
        this.areas = areas;
        this.cuisines = cuisines;
        this.slugs = slugs;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminPlaceRow> list(PlaceStatus status, VerificationStatus verification, Section section,
            String search, PageParams page) {
        Sort newestFirst = Sort.by("createdAt", "id").descending();
        return PageResponse.of(places.findForAdmin(status, verification, section, likePattern(search),
                page.sortedBy(newestFirst)), AdminPlaceRow::from);
    }

    @Transactional(readOnly = true)
    public AdminPlaceResponse get(Long id) {
        return AdminPlaceResponse.from(find(id));
    }

    // ---- Create and edit ---------------------------------------------------

    public AdminPlaceResponse createDestination(Long adminId, DestinationRequest request) {
        Destination destination = new Destination(adminId);
        fill(destination, request);
        return saveNew(destination);
    }

    public AdminPlaceResponse createRestaurant(Long adminId, RestaurantRequest request) {
        Restaurant restaurant = new Restaurant(adminId);
        fill(restaurant, request);
        return saveNew(restaurant);
    }

    public AdminPlaceResponse createListing(Long adminId, ListingRequest request) {
        Listing listing = new Listing(adminId);
        fillShared(listing, request.slug(), request.details());
        return saveNew(listing);
    }

    public AdminPlaceResponse updateListing(Long id, ListingRequest request) {
        Listing listing = listings.findById(id).orElseThrow(AdminPlaceService::notFound);
        checkVersion(listing, request.version());
        return saveChange(listing, AuditAction.UPDATE, () -> fillShared(listing, request.slug(), request.details()));
    }

    public AdminPlaceResponse updateDestination(Long id, DestinationRequest request) {
        Destination destination = destinations.findById(id).orElseThrow(AdminPlaceService::notFound);
        checkVersion(destination, request.version());
        return saveChange(destination, AuditAction.UPDATE, () -> fill(destination, request));
    }

    public AdminPlaceResponse updateRestaurant(Long id, RestaurantRequest request) {
        Restaurant restaurant = restaurants.findById(id).orElseThrow(AdminPlaceService::notFound);
        checkVersion(restaurant, request.version());
        return saveChange(restaurant, AuditAction.UPDATE, () -> fill(restaurant, request));
    }

    // ---- Opening hours -----------------------------------------------------

    public AdminPlaceResponse setOpeningHours(Long id, OpeningHours hours) {
        OpeningHoursRules.problemWith(hours.slots()).ifPresent(problem -> {
            throw new InvalidFieldException("slots", problem);
        });
        checkNotInFuture("verifiedOn", hours.verifiedOn());
        List<OpeningSlot> slots = hours.slots().stream()
                .map(slot -> new OpeningSlot(slot.day(), slot.opensAt(), slot.closesAt()))
                .toList();
        Place place = find(id);
        return saveChange(place, AuditAction.UPDATE,
                () -> place.setOpeningHours(slots, hours.source(), hours.verifiedOn()));
    }

    public AdminPlaceResponse removeOpeningHours(Long id) {
        Place place = find(id);
        return saveChange(place, AuditAction.UPDATE, place::clearOpeningHours);
    }

    // ---- Status ------------------------------------------------------------

    public AdminPlaceResponse publish(Long id) {
        Place place = find(id);
        if (place.getSource() == null) {
            throw new InvalidFieldException("details.source", "is needed before a place can be published");
        }
        return changeStatus(place, Set.of(PlaceStatus.DRAFT), PlaceStatus.ACTIVE, AuditAction.PUBLISH);
    }

    /** Our "delete". The reviews, photos and favourites stay, so a mistake can be undone. */
    public AdminPlaceResponse archive(Long id) {
        return changeStatus(find(id), Set.of(PlaceStatus.DRAFT, PlaceStatus.ACTIVE), PlaceStatus.ARCHIVED,
                AuditAction.ARCHIVE);
    }

    /** Comes back as a draft, because old details should be checked before they are public again. */
    public AdminPlaceResponse restore(Long id) {
        return changeStatus(find(id), Set.of(PlaceStatus.ARCHIVED), PlaceStatus.DRAFT, AuditAction.RESTORE);
    }

    private AdminPlaceResponse changeStatus(Place place, Set<PlaceStatus> allowedFrom, PlaceStatus to,
            AuditAction action) {
        if (!allowedFrom.contains(place.getStatus())) {
            throw new ConflictException("This is not possible while the place has the status " + place.getStatus() + ".");
        }
        return saveChange(place, action, () -> place.changeStatus(to));
    }

    // ---- Helpers -----------------------------------------------------------

    private void fill(Destination destination, DestinationRequest request) {
        fillShared(destination, request.slug(), request.details());
        destination.applyExtras(request.hiddenGem(), request.entryFeeNote());
    }

    private void fill(Restaurant restaurant, RestaurantRequest request) {
        List<Cuisine> found = cuisines.findAllById(request.cuisineIds());
        if (found.size() != request.cuisineIds().size()) {
            throw new InvalidFieldException("cuisineIds", "contains a cuisine that does not exist");
        }
        fillShared(restaurant, request.slug(), request.details());
        restaurant.applyExtras(request.priceLevel(), request.vegType(), found);
    }

    private void fillShared(Place place, String requestedSlug, PlaceDetails details) {
        Category category = categories.findById(details.categoryId())
                .filter(found -> found.getKind().name().equals(place.getType().name()))
                .orElseThrow(() -> new InvalidFieldException("details.categoryId",
                        "is not a category for a " + place.getType().name().toLowerCase()));
        checkNotInFuture("details.verifiedOn", details.verifiedOn());
        checkVerification(details);
        if (details.source() == null && place.getStatus() == PlaceStatus.ACTIVE) {
            throw new InvalidFieldException("details.source", "is needed for verified or published places");
        }
        Area locality = details.areaId() == null ? null : areas.findById(details.areaId())
                .orElseThrow(() -> new InvalidFieldException("details.areaId", "is not an area in our list"));
        // An existing place keeps its slug even if the name changes, so old links keep working.
        String slug = requestedSlug != null ? requestedSlug
                : place.getSlug() != null ? place.getSlug()
                : slugs.createFrom(details.name());
        place.apply(details, category, locality, slug);
    }

    /**
     * The honesty rules. The database checks the same, but here the admin gets a clear
     * message per field instead of a general error.
     */
    private static void checkVerification(PlaceDetails details) {
        if ((details.latitude() == null) != (details.longitude() == null)) {
            throw new InvalidFieldException("details.longitude", "must be given together with the latitude");
        }
        if (details.verification() == VerificationStatus.NEEDS_VERIFICATION) {
            if (details.verifiedOn() != null) {
                throw new InvalidFieldException("details.verifiedOn", "must be empty while the place needs verification");
            }
            return;
        }
        if (details.verifiedOn() == null) {
            throw new InvalidFieldException("details.verifiedOn", "is needed: the day the details were checked");
        }
        if (details.source() == null) {
            throw new InvalidFieldException("details.source", "is needed for verified or published places");
        }
        if (details.verification() == VerificationStatus.VERIFIED && !details.hasPin()) {
            throw new InvalidFieldException("details.latitude", "is needed: a verified place has a checked map pin");
        }
    }

    private AdminPlaceResponse saveNew(Place place) {
        places.saveAndFlush(place);
        AdminPlaceResponse after = AdminPlaceResponse.from(place);
        audit.record(AuditAction.CREATE, AuditEntity.PLACE, place.getId(), null, after);
        return after;
    }

    private AdminPlaceResponse saveChange(Place place, AuditAction action, Runnable change) {
        AdminPlaceResponse before = AdminPlaceResponse.from(place);
        change.run();
        places.saveAndFlush(place); // writes now, so "after" shows the new version number
        AdminPlaceResponse after = AdminPlaceResponse.from(place);
        if (!after.equals(before)) {
            audit.record(action, AuditEntity.PLACE, place.getId(), before, after);
        }
        return after;
    }

    /**
     * @Version alone only notices two saves at the same moment. This also catches the usual
     * case: you open the form, a colleague saves, and minutes later you save your old copy.
     */
    private static void checkVersion(Place place, Integer openedVersion) {
        if (openedVersion == null) {
            throw new InvalidFieldException("version", "is needed when editing");
        }
        if (openedVersion != place.getVersion()) {
            throw new OptimisticLockingFailureException("Place " + place.getId() + " has changed");
        }
    }

    private static void checkNotInFuture(String field, LocalDate date) {
        if (date != null && date.isAfter(CoimbatoreTime.today())) {
            throw new InvalidFieldException(field, "must not be in the future");
        }
    }

    private Place find(Long id) {
        return places.findById(id).orElseThrow(AdminPlaceService::notFound);
    }

    /**
     * Admins look for a name they know, so here a simple "contains" is enough. % and _ are
     * wildcards in SQL LIKE, so they are escaped: searching for "100%" finds "100%", not everything.
     */
    private static String likePattern(String search) {
        String text = Texts.clean(search);
        if (text == null) {
            return null;
        }
        return "%" + text.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }

    private static ResourceNotFoundException notFound() {
        return new ResourceNotFoundException("This place does not exist.");
    }
}
