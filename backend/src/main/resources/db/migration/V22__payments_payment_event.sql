-- Owner: Member B (payments module, Flyway range V20-V39).
-- Append-only history of every state transition on a payment (one row per transition).

CREATE TABLE payments.payment_event (
    id          UUID        PRIMARY KEY,
    payment_id  UUID        NOT NULL REFERENCES payments.payment (id),
    from_status VARCHAR(15) CHECK (from_status IS NULL OR from_status IN (
        'INITIATED',
        'FUNDS_HELD',
        'SENT_TO_BILLER',
        'UNKNOWN',
        'COMPLETED',
        'FAILED',
        'REJECTED',
        'REFUNDED'
    )),
    to_status   VARCHAR(15) NOT NULL CHECK (to_status IN (
        'INITIATED',
        'FUNDS_HELD',
        'SENT_TO_BILLER',
        'UNKNOWN',
        'COMPLETED',
        'FAILED',
        'REJECTED',
        'REFUNDED'
    )),
    reason      VARCHAR(200),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_payment_event_payment_id
    ON payments.payment_event (payment_id, occurred_at ASC);
