package com.nammakovai.osm;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Settings of the weekly OpenStreetMap check (app.osm-sync in application.yaml).
 * The schedule itself is app.osm-sync.cron, read directly by @Scheduled.
 *
 * @param overpassUrl where to send the question. The public server is free; its fair-use
 *                    rule is "one question at a time, not thousands a day". Once a week is far below that.
 * @param timeout     how long to wait for the answer. A large area can take a few minutes.
 * @param retryPause  how long to wait before the one retry when the server is busy
 * @param publishNew  true: new places go live at once, labelled "Needs verification".
 *                    false: they wait as drafts until an admin publishes them.
 */
@ConfigurationProperties("app.osm-sync")
public record OsmSyncProperties(String overpassUrl, Duration timeout, Duration retryPause, Boolean publishNew) {

    public OsmSyncProperties {
        if (overpassUrl == null || overpassUrl.isBlank()) {
            overpassUrl = "https://overpass-api.de/api/interpreter";
        }
        if (timeout == null) {
            timeout = Duration.ofMinutes(4);
        }
        if (retryPause == null) {
            retryPause = Duration.ofSeconds(90);
        }
        if (publishNew == null) {
            publishNew = true;
        }
    }
}
