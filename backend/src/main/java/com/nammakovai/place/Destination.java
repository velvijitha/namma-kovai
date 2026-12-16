package com.nammakovai.place;

import jakarta.persistence.Column;
import jakarta.persistence.DiscriminatorValue;
import jakarta.persistence.Entity;
import jakarta.persistence.PrimaryKeyJoinColumn;
import jakarta.persistence.Table;

/** A place to visit: a temple, park, museum, viewpoint and so on. */
@Entity
@Table(name = "destinations")
@DiscriminatorValue("DESTINATION")
@PrimaryKeyJoinColumn(name = "place_id")
public class Destination extends Place {

    @Column(name = "is_hidden_gem", nullable = false)
    private boolean hiddenGem;

    @Column(name = "entry_fee_note", length = 200)
    private String entryFeeNote;

    protected Destination() {
    }

    public Destination(Long createdBy) {
        super(createdBy);
    }

    public void applyExtras(boolean newHiddenGem, String newEntryFeeNote) {
        this.hiddenGem = newHiddenGem;
        this.entryFeeNote = newEntryFeeNote;
    }

    @Override
    public PlaceType getType() {
        return PlaceType.DESTINATION;
    }

    public boolean isHiddenGem() {
        return hiddenGem;
    }

    public String getEntryFeeNote() {
        return entryFeeNote;
    }
}
