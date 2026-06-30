package com.shortener.ratelimit;

import com.shortener.exception.RateLimitExceededException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class RateLimitInterceptor implements HandlerInterceptor {

    private final RateLimiter rateLimiter;

    public RateLimitInterceptor(RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String clientId = resolveClientId(request);

        if (!rateLimiter.tryAcquire(clientId)) {
            throw new RateLimitExceededException(clientId);
        }

        return true;
    }

    /**
     * Identifies the client for rate-limiting purposes. Prefers an API key header if the
     * caller supplies one (so authenticated clients get their own budget), and falls back
     * to the caller's IP address - taking the first hop from X-Forwarded-For when the
     * service sits behind a load balancer or reverse proxy.
     */
    private String resolveClientId(HttpServletRequest request) {
        String apiKey = request.getHeader("X-API-Key");
        if (apiKey != null && !apiKey.isBlank()) {
            return "key:" + apiKey;
        }

        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            return "ip:" + forwardedFor.split(",")[0].trim();
        }

        return "ip:" + request.getRemoteAddr();
    }
}
