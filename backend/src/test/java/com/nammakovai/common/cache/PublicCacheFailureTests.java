package com.nammakovai.common.cache;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nammakovai.common.exception.ResourceNotFoundException;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.invocation.InvocationOnMock;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Redis is only a helper: the website must work, and never show old data, when it goes away and comes back. */
class PublicCacheFailureTests {

    private static final TypeReference<String> TEXT = new TypeReference<>() {
    };

    private final StringRedisTemplate redis = mock();
    private final Map<String, String> stored = new HashMap<>();
    private boolean down;

    /** A pretend Redis that keeps its values in a map and can be switched off. */
    @BeforeEach
    void pretendToBeRedis() {
        ValueOperations<String, String> values = mock();
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenAnswer(call -> {
            failWhenDown();
            return stored.get(call.<String>getArgument(0));
        });
        doAnswer(this::store).when(values).set(anyString(), anyString());
        doAnswer(this::store).when(values).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    void answersComeFromTheDatabaseWhileRedisIsDownAndNobodyWaitsForItTwice() {
        PublicCache cache = new PublicCache(redis, new JsonMapper(), Duration.ofMinutes(1));
        down = true;

        for (String answer : new String[] {"first", "second", "third"}) {
            assertThat(cache.get("places", "food", TEXT, () -> answer)).isEqualTo(answer);
        }
        // Only the first visitor found out that Redis is gone.
        verify(redis, times(1)).opsForValue();
    }

    @Test
    void aChangeWhileRedisWasDownIsNotForgotten() {
        PublicCache cache = new PublicCache(redis, new JsonMapper(), Duration.ZERO);
        assertThat(cache.get("places", "food", TEXT, () -> "old")).isEqualTo("old");
        assertThat(cache.get("places", "food", TEXT, () -> "not asked")).isEqualTo("old");

        down = true;
        cache.clear(); // An admin changes something, but Redis cannot be told.
        down = false;

        assertThat(cache.get("places", "food", TEXT, () -> "new")).isEqualTo("new");
    }

    @Test
    void brokenJsonIsReplacedAndErrorsOfTheDatabaseAreNotHidden() {
        PublicCache cache = new PublicCache(redis, new JsonMapper(), Duration.ZERO);
        cache.get("places", "food", TEXT, () -> "good");
        stored.replaceAll((key, value) -> key.contains("food") ? "{broken" : value);

        assertThat(cache.get("places", "food", TEXT, () -> "good again")).isEqualTo("good again");
        assertThat(cache.get("places", "food", TEXT, () -> "not asked")).isEqualTo("good again");
        assertThatThrownBy(() -> cache.get("place", "nowhere", TEXT, () -> {
            throw new ResourceNotFoundException("This place does not exist.");
        })).isInstanceOf(ResourceNotFoundException.class);
        assertThat(stored.keySet()).noneMatch(key -> key.contains("nowhere"));
    }

    private Object store(InvocationOnMock call) {
        failWhenDown();
        stored.put(call.getArgument(0), call.getArgument(1));
        return null;
    }

    private void failWhenDown() {
        if (down) {
            throw new RedisConnectionFailureException("Redis is switched off in this test");
        }
    }
}
