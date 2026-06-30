package com.shortener.config;

import com.shortener.ratelimit.RateLimitInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final RateLimitInterceptor rateLimitInterceptor;

    public WebConfig(RateLimitInterceptor rateLimitInterceptor) {
        this.rateLimitInterceptor = rateLimitInterceptor;
    }

    /**
     * Rate limiting applies to the write/management API (/api/**), not the redirect path.
     * The redirect endpoint is what's expected to take the 10K+ req/sec read load from real
     * end users clicking shortened links, and throttling that would defeat the point of the
     * service. /api/shorten is where abuse (mass URL creation) actually needs to be capped.
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(rateLimitInterceptor)
                .addPathPatterns("/api/**");
    }
}
