package com.carwash.service;

import com.carwash.config.TotpProperties;
import com.carwash.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TotpRateLimiterTest {

    private StringRedisTemplate redis;
    private ValueOperations<String, String> ops;
    private TotpProperties props;
    private TotpRateLimiter limiter;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        ops = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(ops);
        props = new TotpProperties();
        limiter = new TotpRateLimiter(redis, props);
    }

    @Test
    void passesWhileBelowBothLimitsAndSetsTtlOnFirstHit() {
        when(ops.increment(anyString())).thenReturn(1L);

        assertThatCode(() -> limiter.check("1.2.3.4", 7L)).doesNotThrowAnyException();
        verify(redis).expire("carwash:totp:rate:ip:1.2.3.4", Duration.ofSeconds(60));
    }

    @Test
    void ipOverLimitIsRejected() {
        when(ops.increment("carwash:totp:rate:ip:1.2.3.4")).thenReturn((long) props.getIpLimitPerMinute() + 1);
        when(ops.increment("carwash:totp:rate:admin:7")).thenReturn(1L);

        assertThatThrownBy(() -> limiter.check("1.2.3.4", 7L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void accountOverLimitIsRejectedEvenFromADifferentIp() {
        when(ops.increment("carwash:totp:rate:ip:5.6.7.8")).thenReturn(1L);
        when(ops.increment("carwash:totp:rate:admin:7")).thenReturn((long) props.getAccountLimitPerMinute() + 1);

        assertThatThrownBy(() -> limiter.check("5.6.7.8", 7L)).isInstanceOf(BusinessException.class);
    }

    @Test
    void exactlyAtTheLimitIsStillAllowed() {
        when(ops.increment(anyString())).thenReturn((long) props.getAccountLimitPerMinute());

        assertThatCode(() -> limiter.check("1.2.3.4", 7L)).doesNotThrowAnyException();
    }

    @Test
    void redisFailureDoesNotBlockLogin() {
        when(ops.increment(anyString())).thenThrow(new RedisConnectionFailureException("down"));

        assertThatCode(() -> limiter.check("1.2.3.4", 7L)).doesNotThrowAnyException();
    }
}
