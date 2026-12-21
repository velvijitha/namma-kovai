package com.nammakovai.place;

import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

/**
 * A hotel, college, hospital, cinema, sports venue, transport hub or service. Its category
 * says which (see the "section" of the category). No fields of its own yet.
 */
@Entity
@Table(name = "listings")
@DiscriminatorValue("LISTING")
@PrimaryKeyJoinColumn(name = "place_id")
public class Listing extends Place {

    protected Listing() {
    }

    public Listing(Long createdBy) {
        super(createdBy);
    }

    @Override
    public PlaceType getType() {
        return PlaceType.LISTING;
    }
}
