package com.shortener.ratelimit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class RateLimiterTest {

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private RateLimiter rateLimiter;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        // 3 requests allowed per 60-second window, for clarity in test assertions
        rateLimiter = new RateLimiter(redisTemplate, 3, 60);
    }

    @Test
    void allowsRequestsUnderTheLimit() {
        when(valueOperations.increment(anyString())).thenReturn(1L, 2L, 3L);

        assertTrue(rateLimiter.tryAcquire("client-1"));
        assertTrue(rateLimiter.tryAcquire("client-1"));
        assertTrue(rateLimiter.tryAcquire("client-1"));
    }

    @Test
    void rejectsRequestsOverTheLimit() {
        when(valueOperations.increment(anyString())).thenReturn(4L);

        assertFalse(rateLimiter.tryAcquire("client-1"));
    }

    @Test
    void setsExpiryOnlyOnFirstRequestInWindow() {
        when(valueOperations.increment(anyString())).thenReturn(1L);

        rateLimiter.tryAcquire("client-1");

        verify(redisTemplate, times(1)).expire(anyString(), any(Duration.class));
    }

    @Test
    void doesNotResetExpiryOnSubsequentRequestsInSameWindow() {
        when(valueOperations.increment(anyString())).thenReturn(2L);

        rateLimiter.tryAcquire("client-1");

        verify(redisTemplate, never()).expire(anyString(), any(Duration.class));
    }

    @Test
    void treatsDifferentClientsIndependently() {
        when(valueOperations.increment(anyString())).thenReturn(4L);

        rateLimiter.tryAcquire("client-1");
        rateLimiter.tryAcquire("client-2");

        verify(valueOperations).increment(argThat(key -> key.contains("client-1")));
        verify(valueOperations).increment(argThat(key -> key.contains("client-2")));
    }
}
