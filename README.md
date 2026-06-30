# URL Shortener

A URL shortening service built with Spring Boot, designed around the constraints that
actually matter for this kind of system: redirects need to be fast and the service needs to
scale horizontally without any shared in-memory state.

## Design

```
POST /api/shorten  →  DB insert (get ID) → Base62-encode ID → DB update (set short code)
GET  /{code}        →  Redis cache lookup → (miss) DB lookup → cache it → 302 redirect
```

**Why the ID gets Base62-encoded instead of generating a random code:** using the database's
own auto-increment ID means there's no collision to check for and no extra round-trip before
insert - encode/decode is a pure, deterministic numeric conversion. The trade-off is that
short codes are sequential and guessable, which is fine for a portfolio/learning project but
worth flagging as something a production system would need to address (e.g. a random salt, or
a non-sequential ID scheme).

**Why Redis sits in front of the database for redirects:** redirects are the hot path - they
need to handle far more traffic than URL creation ever will, since one shortened link can get
clicked thousands of times. Caching the short-code → original-URL mapping means most redirects
never touch the database at all.

**Why the service is stateless:** no in-memory cache, no session affinity. All durable state is
in the relational database; all hot-path state is in Redis. Any instance can serve any request,
so scaling out is just adding more instances behind a load balancer.

**Why rate limiting only applies to `/api/**` and not the redirect path:** the redirect
endpoint is supposed to absorb high read traffic from real users clicking links - throttling it
would defeat the purpose. `/api/shorten` is where abuse (mass URL creation) needs to be capped,
so that's where the rate limiter sits.

## Stack

- Java 17, Spring Boot 3
- Spring Data JPA + MySQL (schema managed by Flyway, not Hibernate auto-DDL)
- Spring Data Redis for caching and the rate limiter's counters
- Docker / docker-compose for local development

## Project structure

```
src/main/java/com/shortener/
├── controller/    UrlShortenerController - shorten, redirect, delete endpoints
├── service/        UrlShortenerService - core logic, caching, TTL handling
├── repository/      ShortUrlRepository - Spring Data JPA
├── model/             ShortUrl - JPA entity
├── ratelimit/          RateLimiter + RateLimitInterceptor - Redis-backed fixed-window limiter
├── config/              RedisConfig, WebConfig
├── dto/                  ShortenRequest, ShortenResponse
├── exception/             domain exceptions + a @RestControllerAdvice handler
└── util/                   Base62Encoder

src/main/resources/
├── application.yml
└── db/migration/V1__create_short_urls_table.sql
```

## Running it

The easiest way to run the full stack (app + MySQL + Redis) locally:

```bash
docker compose up --build
```

The service will be on `http://localhost:8080`.

To run just the tests (no Docker needed - they use Mockito and don't touch a real database or
Redis instance):

```bash
mvn test
```

## API

**Shorten a URL**

```bash
curl -X POST http://localhost:8080/api/shorten \
  -H "Content-Type: application/json" \
  -d '{"url": "https://example.com/some/very/long/path", "ttlSeconds": 86400}'
```

```json
{
  "shortCode": "21",
  "shortUrl": "http://localhost:8080/21",
  "originalUrl": "https://example.com/some/very/long/path",
  "createdAt": "2026-06-30T12:00:00Z",
  "expiresAt": "2026-07-01T12:00:00Z"
}
```

`ttlSeconds` is optional; it defaults to 30 days (`shortener.default-ttl-seconds` in
`application.yml`).

**Use it**

```bash
curl -i http://localhost:8080/21
# HTTP/1.1 302 Found
# Location: https://example.com/some/very/long/path
```

**Delete it**

```bash
curl -X DELETE http://localhost:8080/api/21
```

## Rate limiting

`/api/**` is limited per client (100 requests/minute by default, configurable in
`application.yml`). Clients are identified by an `X-API-Key` header if present, otherwise by
IP address (`X-Forwarded-For` if behind a proxy, falling back to the connecting IP). Exceeding
the limit returns `429 Too Many Requests`.

## What I'd improve next

- Short codes are sequential since they're derived directly from the auto-increment ID - a
  production system would want to obscure or randomize this.
- No authentication on `/api/shorten` or the delete endpoint - anyone can shorten or delete
  any URL right now. An API key or user-scoped ownership model would be the next step.
- The rate limiter is a simple fixed-window counter, which allows bursts right at window
  boundaries (e.g. 100 requests at 0:59 and another 100 at 1:01). A sliding-window or
  token-bucket implementation would smooth that out.
- No load test included; the 10K+ req/sec, sub-10ms numbers describe the kind of target this
  design is built for, not a benchmark run against this exact codebase.
