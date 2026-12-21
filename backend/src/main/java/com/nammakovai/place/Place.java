package com.nammakovai.place;

import com.nammakovai.area.Area;
import com.nammakovai.category.Category;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.place.dto.PlaceDetails;
import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorColumn;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Inheritance;
import jakarta.persistence.InheritanceType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.hibernate.annotations.CreationTimestamp;

/**
 * Everything that destinations and restaurants have in common. JOINED inheritance: the
 * shared columns are in "places", the special ones in "destinations" or "restaurants".
 */
@Entity
@Table(name = "places")
@Inheritance(strategy = InheritanceType.JOINED)
@DiscriminatorColumn(name = "place_type", length = 20)
public abstract class Place {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 120)
    private String name;

    /** The readable part of the web address: /places/marudamalai-temple */
    @Column(nullable = false, length = 140)
    private String slug;

    @Column(name = "short_description", nullable = false, length = 200)
    private String shortDescription;

    @Column(length = 5000)
    private String description;

    @Column(length = 300)
    private String address;

    /** The text on the card, e.g. "R.S. Puram and other branches". */
    @Column(length = 80)
    private String area;

    /** The area page this place appears on. Null when it is not clearly one area. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "area_id")
    private Area locality;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Scope scope = Scope.CITY;

    /** Both null = no checked map pin yet; the website then offers a map search. */
    private Double latitude;

    private Double longitude;

    @Column(length = 20)
    private String phone;

    @Column(name = "website_url", length = 500)
    private String websiteUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PlaceStatus status = PlaceStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20)
    private VerificationStatus verificationStatus = VerificationStatus.NEEDS_VERIFICATION;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private Closure closure;

    @Column(length = 500)
    private String source;

    @Column(name = "last_verified_at")
    private Instant lastVerifiedAt;

    @Column(name = "hours_verified_at")
    private Instant hoursVerifiedAt;

    @Column(name = "hours_source", length = 500)
    private String hoursSource;

    /**
     * Read-only here (insertable/updatable = false). Only PlaceRepository.changeRating writes
     * these two. Otherwise an admin who saves a place would also write back the rating from
     * the moment they opened it, and erase reviews posted in between.
     */
    @Column(name = "rating_sum", nullable = false, insertable = false, updatable = false)
    private int ratingSum;

    @Column(name = "review_count", nullable = false, insertable = false, updatable = false)
    private int reviewCount;

    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    /** Hibernate raises this with every change and refuses to save over a newer version. */
    @Version
    @Column(nullable = false)
    private int version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "place", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder, id")
    private List<PlaceImage> images = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "opening_hours", joinColumns = @JoinColumn(name = "place_id"))
    private Set<OpeningSlot> openingSlots = new HashSet<>();

    protected Place() {
    }

    protected Place(Long createdBy) {
        this.createdBy = createdBy;
    }

    public abstract PlaceType getType();

    /** Copies the fields of the admin form. */
    public void apply(PlaceDetails details, Category newCategory, Area newLocality, String newSlug) {
        this.category = newCategory;
        this.locality = newLocality;
        this.scope = details.scope();
        this.closure = details.closure();
        this.slug = newSlug;
        this.name = details.name();
        this.shortDescription = details.shortDescription();
        this.description = details.description();
        this.address = details.address();
        this.area = details.area();
        this.latitude = details.latitude();
        this.longitude = details.longitude();
        this.phone = details.phone();
        this.websiteUrl = details.websiteUrl();
        this.source = details.source();
        this.verificationStatus = details.verification();
        this.lastVerifiedAt = CoimbatoreTime.startOf(details.verifiedOn());
    }

    public void setOpeningHours(Collection<OpeningSlot> slots, String newSource, LocalDate verifiedOn) {
        this.openingSlots.clear();
        this.openingSlots.addAll(slots);
        this.hoursSource = newSource;
        this.hoursVerifiedAt = CoimbatoreTime.startOf(verifiedOn);
    }

    /** Back to "hours not known". */
    public void clearOpeningHours() {
        setOpeningHours(List.of(), null, null);
    }

    public void changeStatus(PlaceStatus newStatus) {
        this.status = newStatus;
    }

    /** 4.3, or null without reviews. "0 stars" would look like a terrible place. */
    public Double getAverageRating() {
        return reviewCount == 0 ? null : Math.round(10.0 * ratingSum / reviewCount) / 10.0;
    }

    public Optional<PlaceImage> getCoverImage() {
        return images.stream().filter(PlaceImage::isCover).findFirst();
    }

    public Long getId() {
        return id;
    }

    public Category getCategory() {
        return category;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public String getShortDescription() {
        return shortDescription;
    }

    public String getDescription() {
        return description;
    }

    public String getAddress() {
        return address;
    }

    public String getArea() {
        return area;
    }

    public Area getLocality() {
        return locality;
    }

    public Scope getScope() {
        return scope;
    }

    public Closure getClosure() {
        return closure;
    }

    public VerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public String getPhone() {
        return phone;
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }

    public PlaceStatus getStatus() {
        return status;
    }

    public String getSource() {
        return source;
    }

    public Instant getLastVerifiedAt() {
        return lastVerifiedAt;
    }

    public Instant getHoursVerifiedAt() {
        return hoursVerifiedAt;
    }

    public String getHoursSource() {
        return hoursSource;
    }

    public int getReviewCount() {
        return reviewCount;
    }

    public int getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<PlaceImage> getImages() {
        return images;
    }

    public Set<OpeningSlot> getOpeningSlots() {
        return openingSlots;
    }
}
