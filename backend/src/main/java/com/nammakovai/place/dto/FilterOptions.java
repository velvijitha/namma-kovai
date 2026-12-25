package com.nammakovai.place.dto;

import java.util.List;

/**
 * Which filters make sense for a section right now. The website hides a filter that would
 * only ever give an empty list.
 *
 * @param priceLevels the price levels that at least one place has, cheapest first
 * @param reviewed    how many places have a review
 */
public record FilterOptions(List<Integer> priceLevels, long reviewed) {
}
