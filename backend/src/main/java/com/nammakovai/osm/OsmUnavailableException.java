package com.nammakovai.osm;

/** OpenStreetMap could not give a complete answer this time. The run changes nothing and says why. */
public class OsmUnavailableException extends RuntimeException {

    public OsmUnavailableException(String message) {
        super(message);
    }

    public OsmUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
