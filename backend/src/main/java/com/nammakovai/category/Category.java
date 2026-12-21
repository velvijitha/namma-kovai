package com.nammakovai.category;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** ENTITY layer: one object is one row of the "categories" table. */
@Entity
@Table(name = "categories")
public class Category {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Store the name ("EVENT"), never the number: numbers break if the enum is reordered.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategoryKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Section section;

    @Column(nullable = false, length = 60)
    private String name;

    @Column(nullable = false, length = 80)
    private String slug;

    @Column(length = 300)
    private String description;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    /** Hibernate needs an empty constructor to create objects from rows. */
    protected Category() {
    }

    public Long getId() {
        return id;
    }

    public CategoryKind getKind() {
        return kind;
    }

    public Section getSection() {
        return section;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public String getDescription() {
        return description;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }
}
