package com.shortener.service;

import com.shortener.dto.ShortenRequest;
import com.shortener.dto.ShortenResponse;
import com.shortener.exception.ShortUrlNotFoundException;
import com.shortener.model.ShortUrl;
import com.shortener.repository.ShortUrlRepository;
import com.shortener.util.Base62Encoder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Stateless by design: every instance of this service behind a load balancer can serve any
 * request, since all durable state lives in Postgres/MySQL and all hot-path state lives in
 * Redis. There's no in-memory cache or session affinity requirement, which is what lets the
 * API layer scale horizontally just by adding more instances.
 */
@Service
public class UrlShortenerService {

    private final ShortUrlRepository repository;
    private final String baseUrl;
    private final long defaultTtlSeconds;

    public UrlShortenerService(ShortUrlRepository repository,
                                @Value("${shortener.base-url}") String baseUrl,
                                @Value("${shortener.default-ttl-seconds}") long defaultTtlSeconds) {
        this.repository = repository;
        this.baseUrl = baseUrl;
        this.defaultTtlSeconds = defaultTtlSeconds;
    }

    @Transactional
    public ShortenResponse shorten(ShortenRequest request) {
        long ttlSeconds = request.getTtlSeconds() != null ? request.getTtlSeconds() : defaultTtlSeconds;
        Instant expiresAt = ttlSeconds > 0 ? Instant.now().plusSeconds(ttlSeconds) : null;

        ShortUrl entity = new ShortUrl(request.getUrl(), expiresAt);
        entity = repository.save(entity); // flush to get the DB-assigned ID

        String shortCode = Base62Encoder.encode(entity.getId());
        entity.setShortCode(shortCode);
        entity = repository.save(entity);

        return toResponse(entity);
    }

    /**
     * Resolves a short code to its original URL. Results are cached in Redis under the
     * "shortUrls" cache so repeat lookups for the same (hot) short code skip the database
     * entirely until the cache entry's TTL expires.
     */
    @Cacheable(value = "shortUrls", key = "#shortCode", unless = "#result == null")
    public String resolve(String shortCode) {
        ShortUrl entity = repository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));

        if (entity.isExpired()) {
            throw new ShortUrlNotFoundException(shortCode);
        }

        return entity.getOriginalUrl();
    }

    /**
     * Click counting happens outside the cached read path - it's a fire-and-forget async
     * write so it never adds latency to the redirect response itself. @Async only takes
     * effect on calls that go through the Spring proxy (i.e. from another bean, as the
     * controller does here), not on self-invocation within this class.
     */
    @Async
    @Transactional
    public void recordClick(String shortCode) {
        repository.incrementClickCount(shortCode);
    }

    @CacheEvict(value = "shortUrls", key = "#shortCode")
    @Transactional
    public void delete(String shortCode) {
        ShortUrl entity = repository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));
        repository.delete(entity);
    }

    private ShortenResponse toResponse(ShortUrl entity) {
        return new ShortenResponse(
                entity.getShortCode(),
                baseUrl + "/" + entity.getShortCode(),
                entity.getOriginalUrl(),
                entity.getCreatedAt(),
                entity.getExpiresAt()
        );
    }
}
