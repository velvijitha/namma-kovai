package com.nammakovai.place.dto;

import com.nammakovai.place.PlaceImage;
import com.nammakovai.storage.ImageStorage;

/** thumbnailUrl is a small version for cards, so lists load fast on a phone. */
public record ImageResponse(Long id, String url, String thumbnailUrl, String altText, String credit,
        String license, String sourceUrl, int sortOrder, boolean cover) {

    public static ImageResponse from(PlaceImage image) {
        return new ImageResponse(image.getId(),
                ImageStorage.PUBLIC_PATH + image.getStorageKey(),
                ImageStorage.PUBLIC_PATH + ImageStorage.thumbnailKey(image.getStorageKey()),
                image.getAltText(), image.getCredit(), image.getLicense(), image.getSourceUrl(),
                image.getSortOrder(), image.isCover());
    }
}
