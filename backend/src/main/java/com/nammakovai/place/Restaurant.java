package com.nammakovai.place;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/** A place to eat: a restaurant, cafe, street food stall and so on. */
@Entity
@Table(name = "restaurants")
@DiscriminatorValue("RESTAURANT")
@PrimaryKeyJoinColumn(name = "place_id")
public class Restaurant extends Place {

    /** 1 = budget ... 4 = expensive. Null = unknown, we never guess. */
    @Column(name = "price_level")
    private Integer priceLevel;

    @Enumerated(EnumType.STRING)
    @Column(name = "veg_type", length = 20)
    private VegType vegType;

    @ManyToMany
    @JoinTable(name = "restaurant_cuisines",
            joinColumns = @JoinColumn(name = "restaurant_id"),
            inverseJoinColumns = @JoinColumn(name = "cuisine_id"))
    private Set<Cuisine> cuisines = new HashSet<>();

    protected Restaurant() {
    }

    public Restaurant(Long createdBy) {
        super(createdBy);
    }

    public void applyExtras(Integer newPriceLevel, VegType newVegType, Collection<Cuisine> newCuisines) {
        this.priceLevel = newPriceLevel;
        this.vegType = newVegType;
        this.cuisines.retainAll(newCuisines);
        this.cuisines.addAll(newCuisines);
    }

    @Override
    public PlaceType getType() {
        return PlaceType.RESTAURANT;
    }

    public Integer getPriceLevel() {
        return priceLevel;
    }

    public VegType getVegType() {
        return vegType;
    }

    public Set<Cuisine> getCuisines() {
        return cuisines;
    }
}
