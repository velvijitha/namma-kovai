package com.nammakovai.place.dto;

import com.nammakovai.place.Cuisine;

public record CuisineResponse(Long id, String name, String slug) {

    public static CuisineResponse from(Cuisine cuisine) {
        return new CuisineResponse(cuisine.getId(), cuisine.getName(), cuisine.getSlug());
    }
}
