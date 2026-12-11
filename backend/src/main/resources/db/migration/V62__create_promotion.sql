-- Owner: Member D (fees module, Flyway range V60-V79)
-- Biller-level promotional zero-fee periods (FR-16, FR-24).

CREATE TABLE fees.promotion (
    id         UUID         PRIMARY KEY,
    biller_id  UUID         NOT NULL,
    name       VARCHAR(120) NOT NULL,
    starts_at  TIMESTAMPTZ  NOT NULL,
    ends_at    TIMESTAMPTZ  NOT NULL,
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CHECK (ends_at > starts_at)
);

CREATE INDEX idx_promotion_biller_window
    ON fees.promotion (biller_id, starts_at, ends_at)
    WHERE active = TRUE;
