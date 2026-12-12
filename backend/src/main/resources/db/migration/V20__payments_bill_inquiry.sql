-- Owner: Member B (payments module, Flyway range V20-V39).
-- Quoted bill inquiry cached before payment execution (FR-8).

CREATE SCHEMA IF NOT EXISTS payments;

CREATE TABLE payments.bill_inquiry (
    id             UUID           PRIMARY KEY,
    reference      VARCHAR(40)    NOT NULL UNIQUE,
    customer_id    UUID           NOT NULL,
    service_id     UUID           NOT NULL,
    biller_code    VARCHAR(20)    NOT NULL,
    account_number VARCHAR(60)    NOT NULL,
    customer_name  VARCHAR(120),
    inputs_json    TEXT           NOT NULL DEFAULT '{}',
    bill_amount    NUMERIC(19, 2) NOT NULL CHECK (bill_amount > 0),
    fee            NUMERIC(19, 2) NOT NULL CHECK (fee >= 0),
    total          NUMERIC(19, 2) NOT NULL CHECK (total = bill_amount + fee),
    expires_at     TIMESTAMPTZ    NOT NULL,
    created_at     TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE INDEX idx_bill_inquiry_customer_id
    ON payments.bill_inquiry (customer_id, created_at DESC);
