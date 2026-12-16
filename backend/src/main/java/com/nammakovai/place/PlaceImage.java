package com.nammakovai.place;

import com.nammakovai.place.dto.ImageDetails;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One photo of a place. The file is in the upload folder; this row says what it shows and who made it. */
@Entity
@Table(name = "place_images")
public class PlaceImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false, updatable = false)
    private Place place;

    @Column(name = "storage_key", nullable = false, updatable = false)
    private String storageKey;

    @Column(name = "alt_text", nullable = false, length = 250)
    private String altText;

    @Column(nullable = false, length = 150)
    private String credit;

    @Column(nullable = false, length = 60)
    private String license;

    @Column(name = "source_url", length = 500)
    private String sourceUrl;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "is_cover", nullable = false)
    private boolean cover;

    protected PlaceImage() {
    }

    public PlaceImage(Place place, String storageKey, ImageDetails details, boolean cover) {
        this.place = place;
        this.storageKey = storageKey;
        this.cover = cover;
        apply(details);
    }

    public void apply(ImageDetails details) {
        this.altText = details.altText();
        this.credit = details.credit();
        this.license = details.license();
        this.sourceUrl = details.sourceUrl();
        this.sortOrder = details.sortOrder();
    }

    public void makeCover() {
        this.cover = true;
    }

    public Long getId() {
        return id;
    }

    public Place getPlace() {
        return place;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getAltText() {
        return altText;
    }

    public String getCredit() {
        return credit;
    }

    public String getLicense() {
        return license;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isCover() {
        return cover;
    }
}
