package com.nammakovai.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.nammakovai.common.exception.TooManyRequestsException;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/** Whoever stops Redis must not get unlimited guesses. (GuessingTests check the limits with a real Redis.) */
class RateLimiterTests {

    private final StringRedisTemplate redis = mock();
    private final RateLimiter limiter = new RateLimiter(redis, Duration.ofMinutes(1));

    @BeforeEach
    void switchRedisOff() {
        when(redis.execute(any(RedisScript.class), anyList(), any()))
                .thenThrow(new RedisConnectionFailureException("Redis is switched off in this test"));
    }

    @Test
    void countsInMemoryWhileRedisIsDown() {
        for (int i = 1; i <= 10; i++) {
            limiter.check(Limit.LOGIN, "asha");
        }
        assertThatThrownBy(() -> limiter.check(Limit.LOGIN, "asha"))
                .isInstanceOf(TooManyRequestsException.class).hasMessageContaining("15 minutes");
        assertThatCode(() -> limiter.check(Limit.LOGIN, "somebody else")).doesNotThrowAnyException();
        assertThatCode(() -> limiter.check(Limit.REGISTER, "asha")).doesNotThrowAnyException();
        // Only the first attempt waited for Redis.
        verify(redis, times(1)).execute(any(RedisScript.class), anyList(), any());

        limiter.forget(Limit.LOGIN, "asha");
        assertThatCode(() -> limiter.check(Limit.LOGIN, "asha")).doesNotThrowAnyException();
    }

    @Test
    void aFloodFromManyAddressesCannotFillTheMemory() {
        for (int i = 0; i < RateLimiter.MOST_LOCAL_COUNTERS + 500; i++) {
            limiter.check(Limit.REQUESTS, "address " + i);
        }
        assertThat(limiter.localCounters()).isBetween(1, RateLimiter.MOST_LOCAL_COUNTERS);
    }

    @Test
    void theWaitingTimeIsWrittenForPeople() {
        assertThat(new TooManyRequestsException(Duration.ofSeconds(899))).hasMessageEndingWith("in 15 minutes.");
        assertThat(new TooManyRequestsException(Duration.ofSeconds(61))).hasMessageEndingWith("in 2 minutes.");
        assertThat(new TooManyRequestsException(Duration.ofSeconds(20))).hasMessageEndingWith("in a minute.");
        assertThat(new TooManyRequestsException(Duration.ZERO).getSeconds()).isEqualTo(1);
    }

    @Test
    void anIpv6CustomerIsOneCustomerWithAllTheirAddresses() {
        assertThat(ClientAddress.shorten("2001:db8:1:2::1"))
                .isEqualTo(ClientAddress.shorten("2001:db8:1:2:ffff:ffff:ffff:ffff"))
                .isNotEqualTo(ClientAddress.shorten("2001:db8:1:3::1"));
        assertThat(ClientAddress.shorten("203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(ClientAddress.shorten("::ffff:203.0.113.7")).isEqualTo("203.0.113.7");
        assertThat(ClientAddress.shorten("not:an:address")).isEqualTo("not:an:address");
    }
}
