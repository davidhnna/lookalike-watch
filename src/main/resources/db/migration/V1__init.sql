-- Brands we protect. allowlisted_domains are the client's own legitimate domains: never alerted on.
CREATE TABLE monitored_brands (
    id                  BIGSERIAL PRIMARY KEY,
    name                TEXT        NOT NULL,
    primary_domain      TEXT        NOT NULL UNIQUE,
    keywords            TEXT[]      NOT NULL DEFAULT '{}',
    allowlisted_domains TEXT[]      NOT NULL DEFAULT '{}'
);

-- Lookalike domains, either generated (PERMUTATION) or observed in Certificate Transparency (CT_LOG).
-- domain is the ASCII/punycode form; unicode_domain is for display.
CREATE TABLE candidates (
    id                BIGSERIAL PRIMARY KEY,
    brand_id          BIGINT      NOT NULL REFERENCES monitored_brands (id) ON DELETE CASCADE,
    domain            TEXT        NOT NULL,
    unicode_domain    TEXT        NOT NULL,
    generation_method TEXT        NOT NULL,
    detail            TEXT        NOT NULL DEFAULT '',
    source            TEXT        NOT NULL CHECK (source IN ('PERMUTATION', 'CT_LOG')),
    first_seen_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT candidates_brand_domain_uq UNIQUE (brand_id, domain)
);

-- One row per DNS check (or CT sighting). dns_status lets transient failures be stored without
-- being mistaken for "domain disappeared".
CREATE TABLE observations (
    id              BIGSERIAL PRIMARY KEY,
    candidate_id    BIGINT      NOT NULL REFERENCES candidates (id) ON DELETE CASCADE,
    observed_at     TIMESTAMPTZ NOT NULL,
    dns_status      TEXT        NOT NULL,
    has_a           BOOLEAN     NOT NULL,
    has_mx          BOOLEAN     NOT NULL,
    has_ns          BOOLEAN     NOT NULL,
    resolved_ips    TEXT[]      NOT NULL DEFAULT '{}',
    cert_seen       BOOLEAN     NOT NULL DEFAULT FALSE,
    cert_issuer     TEXT,
    cert_not_before TIMESTAMPTZ
);

CREATE INDEX observations_candidate_time_idx ON observations (candidate_id, observed_at DESC, id DESC);

-- Delivered alerts. reason is a stable code (NEWLY_RESOLVING, GAINED_MX, ...). The unique key
-- guarantees one alert per candidate + reason per delivery channel, so a dry-run never suppresses
-- the first real Discord delivery.
CREATE TABLE alerts (
    id           BIGSERIAL PRIMARY KEY,
    candidate_id BIGINT      NOT NULL REFERENCES candidates (id) ON DELETE CASCADE,
    severity     TEXT        NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH')),
    reason       TEXT        NOT NULL,
    channel      TEXT        NOT NULL,
    message      TEXT        NOT NULL,
    sent_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT alerts_candidate_reason_channel_uq UNIQUE (candidate_id, reason, channel)
);
