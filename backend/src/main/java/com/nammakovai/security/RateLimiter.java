package com.nammakovai.security;

import com.nammakovai.common.exception.TooManyRequestsException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/**
 * Counts how often somebody did something, and refuses when it was too often. The counters are in
 * Redis, because they must survive a restart and be shared if we ever run two backends.
 *
 * When Redis is down, this backend counts in its own memory. Letting everybody through would mean
 * that whoever manages to stop Redis may guess passwords again.
 */
@Component
public class RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RateLimiter.class);

    private static final String PREFIX = "namma-kovai:limit:";

    /** After an error, do not wait for Redis again at every request. */
    private static final Duration PAUSE = Duration.ofSeconds(30);

    /** So that a flood from many addresses cannot fill our memory. */
    static final int MOST_LOCAL_COUNTERS = 10_000;

    /**
     * Adds one, and starts the clock with the first one. Redis runs a script as one step, so a
     * counter can never be left without an end. Returns the count and the milliseconds left.
     */
    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> COUNT = RedisScript.of("""
            local count = redis.call('INCR', KEYS[1])
            if count == 1 then redis.call('PEXPIRE', KEYS[1], ARGV[1]) end
            return {count, redis.call('PTTL', KEYS[1])}
            """, List.class);

    private record Counter(long count, long endsAt) {
    }

    private final StringRedisTemplate redis;
    private final Duration pause;
    private final Map<String, Counter> local = new ConcurrentHashMap<>();
    private volatile long pausedUntil;

    @Autowired
    public RateLimiter(StringRedisTemplate redis) {
        this(redis, PAUSE);
    }

    /** For the tests, which cannot wait half a minute. */
    RateLimiter(StringRedisTemplate redis, Duration pause) {
        this.redis = redis;
        this.pause = pause;
    }

    /**
     * Counts one attempt. Call it BEFORE the work: 50 guesses sent at the same moment would
     * otherwise all pass before the first one is counted.
     *
     * @param who an e-mail address, a user ID or an internet address
     * @throws TooManyRequestsException if there were too many already
     */
    public void check(Limit limit, String who) {
        String key = key(limit, who);
        Counter counter = countInRedis(limit, key);
        if (counter == null) {
            counter = countHere(limit, key);
        }
        if (counter.count() > limit.times) {
            throw new TooManyRequestsException(
                    Duration.ofMillis(Math.max(0, counter.endsAt() - System.currentTimeMillis())));
        }
    }

    /** Starts again at zero, e.g. after the right password. */
    public void forget(Limit limit, String who) {
        String key = key(limit, who);
        local.remove(key);
        if (!paused()) {
            try {
                redis.delete(key);
            } catch (DataAccessException ex) {
                pause(ex);
            }
        }
    }

    private Counter countInRedis(Limit limit, String key) {
        if (paused()) {
            return null;
        }
        try {
            List<?> result = redis.execute(COUNT, List.of(key), String.valueOf(limit.window.toMillis()));
            return new Counter((Long) result.get(0), System.currentTimeMillis() + (Long) result.get(1));
        } catch (DataAccessException ex) {
            pause(ex);
            return null;
        }
    }

    private Counter countHere(Limit limit, String key) {
        long now = System.currentTimeMillis();
        if (local.size() >= MOST_LOCAL_COUNTERS) {
            local.values().removeIf(counter -> counter.endsAt() <= now);
            if (local.size() >= MOST_LOCAL_COUNTERS) {
                local.clear();
            }
        }
        return local.compute(key, (same, old) -> old == null || old.endsAt() <= now
                ? new Counter(1, now + limit.window.toMillis())
                : new Counter(old.count() + 1, old.endsAt()));
    }

    /** For the tests. */
    int localCounters() {
        return local.size();
    }

    /** E-mail and internet addresses are personal data. A counter only needs to recognise them. */
    private static String key(Limit limit, String who) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(who.getBytes(StandardCharsets.UTF_8));
            return PREFIX + limit + ":" + HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private boolean paused() {
        return System.currentTimeMillis() < pausedUntil;
    }

    private void pause(DataAccessException ex) {
        pausedUntil = System.currentTimeMillis() + pause.toMillis();
        log.warn("Redis does not answer, so attempts are counted in memory for {} seconds: {}", pause.toSeconds(),
                ex.getMessage());
    }
}
