package com.nammakovai.common.cache;

import java.time.Duration;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Remembers finished answers in Redis, which keeps everything in memory. The first visitor who
 * opens "Food" waits for the database; the next ones get the same answer in a few milliseconds.
 * Only for answers that are the same for everybody. Never put anything about one user in here.
 *
 * How old answers disappear: every key contains a random "version". When an admin changes
 * something, we only write a new version. From then on nobody asks for the old keys any more, and
 * Redis deletes them after ten minutes. This is also safe when somebody reads at the very moment
 * of a change: the old answer is then stored under the old version, where nobody finds it.
 *
 * Redis only makes things faster. When it is down, every answer comes from the database.
 */
@Component
public class PublicCache {

    private static final Logger log = LoggerFactory.getLogger(PublicCache.class);

    /** Also the longest time a change could stay unseen if it was made directly in the database. */
    static final Duration TIME_TO_LIVE = Duration.ofMinutes(10);

    /** After an error we leave Redis alone for a while. Otherwise every visitor would wait for it to time out. */
    private static final Duration PAUSE = Duration.ofSeconds(30);

    private static final String PREFIX = "namma-kovai:";
    private static final String VERSION = PREFIX + "version";

    private final StringRedisTemplate redis;
    private final JsonMapper json;
    private final Duration pause;
    private volatile long pausedUntil;
    /** The data changed while Redis was away, so what it still holds may be old. */
    private volatile boolean clearMissed;

    @Autowired
    public PublicCache(StringRedisTemplate redis, JsonMapper json) {
        this(redis, json, PAUSE);
    }

    /** For the tests, which cannot wait half a minute. */
    PublicCache(StringRedisTemplate redis, JsonMapper json, Duration pause) {
        this.redis = redis;
        this.json = json;
        this.pause = pause;
    }

    /**
     * @param name     what is asked, e.g. "places"
     * @param question everything the answer depends on, e.g. the filters and the page
     * @param type     the type to turn the stored JSON back into
     * @param loader   gets the answer from the database when we do not have it yet
     */
    public <T> T get(String name, Object question, TypeReference<T> type, Supplier<T> loader) {
        String key = null;
        if (!paused()) {
            try {
                key = PREFIX + version() + ":" + name + ":" + json.writeValueAsString(question);
                String stored = redis.opsForValue().get(key);
                if (stored != null) {
                    return json.readValue(stored, type);
                }
            } catch (DataAccessException ex) {
                key = null;
                pause(ex);
            } catch (JacksonException ex) {
                log.warn("Could not read the cached answer for {}", name, ex);
            }
        }
        // Not inside the "try": a "not found" from here must reach the visitor.
        T answer = loader.get();
        if (key != null) {
            try {
                redis.opsForValue().set(key, json.writeValueAsString(answer), TIME_TO_LIVE);
            } catch (DataAccessException ex) {
                pause(ex);
            }
        }
        return answer;
    }

    /**
     * Call it in the transaction that changes something visitors can see. The cache is cleared once
     * the change is saved. Earlier would be wrong: somebody could store the old data again.
     */
    public void clearAfterCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            clear();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                clear();
            }
        });
    }

    /** Also at every start: a new version of the app may expect other fields in the JSON. */
    @EventListener(ApplicationReadyEvent.class)
    public void clear() {
        if (paused()) {
            clearMissed = true;
            return;
        }
        try {
            startNewVersion();
        } catch (DataAccessException ex) {
            clearMissed = true;
            pause(ex);
        }
    }

    private String version() {
        if (clearMissed) {
            // First forget the note, then do the work. If a change comes in between, it notes it again.
            clearMissed = false;
            try {
                return startNewVersion();
            } catch (DataAccessException ex) {
                clearMissed = true;
                throw ex;
            }
        }
        String version = redis.opsForValue().get(VERSION);
        return version != null ? version : startNewVersion();
    }

    /** Random and not a counter: after a restart of Redis a counter would begin again with old numbers. */
    private String startNewVersion() {
        String version = UUID.randomUUID().toString().substring(0, 8);
        redis.opsForValue().set(VERSION, version);
        return version;
    }

    private boolean paused() {
        return System.currentTimeMillis() < pausedUntil;
    }

    private void pause(DataAccessException ex) {
        pausedUntil = System.currentTimeMillis() + pause.toMillis();
        log.warn("Redis does not answer, so the next {} seconds work without the cache: {}", pause.toSeconds(),
                ex.getMessage());
    }
}
