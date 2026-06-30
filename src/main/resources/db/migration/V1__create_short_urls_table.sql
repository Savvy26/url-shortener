CREATE TABLE short_urls (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    original_url    VARCHAR(2048) NOT NULL,
    short_code      VARCHAR(16)   NULL,
    created_at      TIMESTAMP     NOT NULL,
    expires_at      TIMESTAMP     NULL,
    click_count     BIGINT        NOT NULL DEFAULT 0,

    CONSTRAINT uq_short_code UNIQUE (short_code)
);

CREATE INDEX idx_short_urls_expires_at ON short_urls (expires_at);
