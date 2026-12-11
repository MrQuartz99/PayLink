-- Owner: Member D (fraud module, Flyway range V60-V79)
-- Creates the fraud schema and runtime-configurable fraud_setting table (FR-18, FR-19, FR-24).

CREATE SCHEMA IF NOT EXISTS fraud;

CREATE TABLE fraud.fraud_setting (
    key        VARCHAR(64) PRIMARY KEY,
    value      VARCHAR(64) NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
