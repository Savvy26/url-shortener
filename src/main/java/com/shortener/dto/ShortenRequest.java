package com.shortener.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

public class ShortenRequest {

    @NotBlank(message = "url must not be blank")
    @Pattern(regexp = "^https?://.+", message = "url must start with http:// or https://")
    private String url;

    /**
     * Optional time-to-live in seconds. If omitted, the default TTL configured in
     * application.yml is used (see shortener.default-ttl-seconds).
     */
    @Positive(message = "ttlSeconds must be positive")
    private Long ttlSeconds;

    public ShortenRequest() {
    }

    public ShortenRequest(String url, Long ttlSeconds) {
        this.url = url;
        this.ttlSeconds = ttlSeconds;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public Long getTtlSeconds() {
        return ttlSeconds;
    }

    public void setTtlSeconds(Long ttlSeconds) {
        this.ttlSeconds = ttlSeconds;
    }
}
