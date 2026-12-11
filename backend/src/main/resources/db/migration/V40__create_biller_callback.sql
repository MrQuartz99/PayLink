-- Owner: Member C (integration module, Flyway range V40-V59).
-- The unique event id makes TopUpNet callback retries idempotent.
CREATE SCHEMA IF NOT EXISTS integration;

CREATE TABLE integration.biller_callback (
    event_id          VARCHAR(120) PRIMARY KEY,
    payment_ref       VARCHAR(120) NOT NULL,
    biller_reference  VARCHAR(120),
    status            VARCHAR(20) NOT NULL CHECK (status IN ('SUCCESS', 'FAILED')),
    amount            NUMERIC(19,2),
    currency          VARCHAR(3),
    error_code        VARCHAR(80),
    message           TEXT,
    occurred_at       TIMESTAMPTZ NOT NULL,
    received_at       TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_biller_callback_payment_ref
    ON integration.biller_callback (payment_ref, received_at DESC);
