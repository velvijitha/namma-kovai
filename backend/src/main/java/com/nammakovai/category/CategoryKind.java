package com.nammakovai.category;

/**
 * Which Java class a place in this category is. Must match the ck_categories_kind rule
 * in the database.
 */
public enum CategoryKind {
    DESTINATION,
    RESTAURANT,
    /** Hotels, colleges, hospitals, cinemas and everything else without fields of its own. */
    LISTING,
    EVENT
}
