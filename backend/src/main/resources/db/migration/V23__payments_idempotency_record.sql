-- Owner: Member B (payments module, Flyway range V20-V39).
-- Guarantees FR-10 / Hard Case 1 idempotency via a unique index on idempotency_key.

CREATE TABLE payments.idempotency_record (
    id              UUID        PRIMARY KEY,
    idempotency_key VARCHAR(80) NOT NULL,
    request_hash    CHAR(64)    NOT NULL,
    payment_id      UUID        NOT NULL REFERENCES payments.payment (id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_idempotency_record_key
    ON payments.idempotency_record (idempotency_key);

CREATE INDEX idx_idempotency_record_payment_id
    ON payments.idempotency_record (payment_id);
