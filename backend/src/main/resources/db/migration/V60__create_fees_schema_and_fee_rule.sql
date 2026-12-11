-- Owner: Member D (fees module, Flyway range V60-V79)
-- Creates the fees schema and fee_rule table (FR-16, FR-24).

CREATE SCHEMA IF NOT EXISTS fees;

CREATE TABLE fees.fee_rule (
    id           UUID           PRIMARY KEY,
    service_id   UUID           NOT NULL UNIQUE,
    type         VARCHAR(20)    NOT NULL CHECK (type IN ('FIXED', 'PERCENTAGE', 'TIERED')),
    fixed_amount NUMERIC(19, 2) CHECK (fixed_amount IS NULL OR fixed_amount >= 0),
    percentage   NUMERIC(5, 4)  CHECK (percentage IS NULL OR (percentage >= 0 AND percentage <= 1)),
    minimum_fee  NUMERIC(19, 2) CHECK (minimum_fee IS NULL OR minimum_fee >= 0),
    active       BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ    NOT NULL DEFAULT now()
);
