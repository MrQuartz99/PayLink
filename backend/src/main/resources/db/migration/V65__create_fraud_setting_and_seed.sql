-- Owner: Member D (fraud module, Flyway range V60-V79)
-- Creates the fraud schema, the runtime-configurable fraud_setting table and its
-- default limits (FR-18, FR-19, FR-24).

CREATE SCHEMA IF NOT EXISTS fraud;

CREATE TABLE fraud.fraud_setting (
    key        VARCHAR(64) PRIMARY KEY,
    value      VARCHAR(64) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO fraud.fraud_setting (key, value) VALUES
    ('single_payment_min',      '5.00'),
    ('single_payment_max',      '10000.00'),
    ('daily_limit_basic',       '5000.00'),
    ('daily_limit_verified',    '30000.00'),
    ('velocity_window_seconds', '60'),
    ('velocity_max_payments',   '5'),
    ('velocity_block_minutes',  '10');
