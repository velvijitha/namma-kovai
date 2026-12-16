package com.nammakovai.storage;

/**
 * Where photos are kept. It is an interface so that a cloud storage can replace the
 * local folder later without changing any other code.
 */
public interface ImageStorage {

    /** Browsers load photos from /media/... */
    String PUBLIC_PATH = "/media/";

    /** Saves both sizes and returns the key of the normal one. */
    String save(ProcessedImage image);

    /** Deletes both sizes. Does nothing if they are already gone. */
    void delete(String key);

    static String thumbnailKey(String key) {
        return key.replace(".jpg", "-small.jpg");
    }
}
