package com.shortener.service;

import com.shortener.dto.ShortenRequest;
import com.shortener.dto.ShortenResponse;
import com.shortener.exception.ShortUrlNotFoundException;
import com.shortener.model.ShortUrl;
import com.shortener.repository.ShortUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UrlShortenerServiceTest {

    private static final String BASE_URL = "http://short.test";
    private static final long DEFAULT_TTL_SECONDS = 86400;

    private ShortUrlRepository repository;
    private UrlShortenerService service;

    @BeforeEach
    void setUp() {
        repository = mock(ShortUrlRepository.class);
        service = new UrlShortenerService(repository, BASE_URL, DEFAULT_TTL_SECONDS);
    }

    @Test
    void shortenAssignsBase62CodeDerivedFromGeneratedId() throws Exception {
        // First save (to obtain the DB-assigned ID) returns an entity with id=125.
        // Base62Encoder.encode(125) == "21" - verified independently in Base62EncoderTest.
        when(repository.save(any(ShortUrl.class))).thenAnswer(invocation -> {
            ShortUrl entity = invocation.getArgument(0);
            if (entity.getId() == null) {
                setId(entity, 125L);
            }
            return entity;
        });

        ShortenRequest request = new ShortenRequest("https://example.com/some/long/path", null);
        ShortenResponse response = service.shorten(request);

        assertEquals("21", response.getShortCode());
        assertEquals(BASE_URL + "/21", response.getShortUrl());
        assertEquals("https://example.com/some/long/path", response.getOriginalUrl());
        verify(repository, times(2)).save(any(ShortUrl.class));
    }

    @Test
    void shortenUsesDefaultTtlWhenNoneProvided() {
        when(repository.save(any(ShortUrl.class))).thenAnswer(invocation -> {
            ShortUrl entity = invocation.getArgument(0);
            try {
                if (entity.getId() == null) setId(entity, 1L);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return entity;
        });

        Instant before = Instant.now();
        ShortenResponse response = service.shorten(new ShortenRequest("https://example.com", null));
        Instant after = Instant.now().plusSeconds(DEFAULT_TTL_SECONDS + 1);

        assertNotNull(response.getExpiresAt());
        assertTrue(response.getExpiresAt().isAfter(before.plusSeconds(DEFAULT_TTL_SECONDS - 5)));
        assertTrue(response.getExpiresAt().isBefore(after));
    }

    @Test
    void shortenHonorsExplicitTtl() {
        when(repository.save(any(ShortUrl.class))).thenAnswer(invocation -> {
            ShortUrl entity = invocation.getArgument(0);
            try {
                if (entity.getId() == null) setId(entity, 2L);
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return entity;
        });

        ShortenResponse response = service.shorten(new ShortenRequest("https://example.com", 60L));

        assertNotNull(response.getExpiresAt());
        assertTrue(response.getExpiresAt().isBefore(Instant.now().plusSeconds(65)));
    }

    @Test
    void resolveReturnsOriginalUrlForExistingActiveCode() {
        ShortUrl entity = new ShortUrl("https://example.com", Instant.now().plusSeconds(3600));
        entity.setShortCode("abc123");
        when(repository.findByShortCode("abc123")).thenReturn(Optional.of(entity));

        String result = service.resolve("abc123");

        assertEquals("https://example.com", result);
    }

    @Test
    void resolveThrowsWhenCodeDoesNotExist() {
        when(repository.findByShortCode("missing")).thenReturn(Optional.empty());

        assertThrows(ShortUrlNotFoundException.class, () -> service.resolve("missing"));
    }

    @Test
    void resolveThrowsWhenCodeHasExpired() {
        ShortUrl expired = new ShortUrl("https://example.com", Instant.now().minusSeconds(10));
        expired.setShortCode("expired1");
        when(repository.findByShortCode("expired1")).thenReturn(Optional.of(expired));

        assertThrows(ShortUrlNotFoundException.class, () -> service.resolve("expired1"));
    }

    @Test
    void deleteRemovesExistingEntity() {
        ShortUrl entity = new ShortUrl("https://example.com", null);
        entity.setShortCode("abc123");
        when(repository.findByShortCode("abc123")).thenReturn(Optional.of(entity));

        service.delete("abc123");

        verify(repository).delete(entity);
    }

    @Test
    void deleteThrowsWhenCodeDoesNotExist() {
        when(repository.findByShortCode("missing")).thenReturn(Optional.empty());

        assertThrows(ShortUrlNotFoundException.class, () -> service.delete("missing"));
        verify(repository, never()).delete(any());
    }

    /**
     * ShortUrl.id is only ever assigned by JPA's IDENTITY generation strategy in real usage,
     * so there's no production setter for it. Reflection is the least invasive way to
     * simulate "the database assigned this row an ID" in a plain Mockito unit test.
     */
    private static void setId(ShortUrl entity, long id) throws Exception {
        Field idField = ShortUrl.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(entity, id);
    }
}
