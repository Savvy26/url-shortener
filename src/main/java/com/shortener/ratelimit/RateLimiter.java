package com.shortener.ratelimit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Fixed-window rate limiter backed by Redis.
 *
 * Each client gets a counter key scoped to the current window (e.g. "ratelimit:{clientId}:{windowStart}").
 * INCR is atomic in Redis, so concurrent requests from the same client across multiple
 * application instances are still counted correctly without any application-level locking.
 * The key is given a TTL slightly longer than the window so it self-cleans even if a
 * client goes silent mid-window.
 */
@Component
public class RateLimiter {

    private final StringRedisTemplate redisTemplate;
    private final int maxRequestsPerWindow;
    private final Duration windowSize;

    public RateLimiter(StringRedisTemplate redisTemplate,
                        @Value("${shortener.rate-limit.max-requests}") int maxRequestsPerWindow,
                        @Value("${shortener.rate-limit.window-seconds}") long windowSeconds) {
        this.redisTemplate = redisTemplate;
        this.maxRequestsPerWindow = maxRequestsPerWindow;
        this.windowSize = Duration.ofSeconds(windowSeconds);
    }

    /**
     * Returns true if the client is still within their allowed request budget for the
     * current window, incrementing their counter as a side effect.
     */
    public boolean tryAcquire(String clientId) {
        long windowStart = currentWindowStart();
        String key = "ratelimit:" + clientId + ":" + windowStart;

        Long count = redisTemplate.opsForValue().increment(key);
        if (count != null && count == 1L) {
            // First request in this window - set expiry so the key cleans itself up.
            redisTemplate.expire(key, windowSize.plusSeconds(5));
        }

        return count != null && count <= maxRequestsPerWindow;
    }

    private long currentWindowStart() {
        long nowSeconds = System.currentTimeMillis() / 1000;
        long windowSeconds = windowSize.getSeconds();
        return (nowSeconds / windowSeconds) * windowSeconds;
    }
}
