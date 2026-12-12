-- Owner: Member B (payments module, Flyway range V20-V39).
-- Persisted Command tasks for querying biller status of UNKNOWN payments at 1, 5, 15 min (FR-13).

CREATE TABLE payments.retry_task (
    id          UUID        PRIMARY KEY,
    payment_id  UUID        NOT NULL REFERENCES payments.payment (id),
    payment_ref VARCHAR(40) NOT NULL,
    biller_code VARCHAR(20) NOT NULL,
    attempt     SMALLINT    NOT NULL CHECK (attempt >= 1),
    run_at      TIMESTAMPTZ NOT NULL,
    status      VARCHAR(12) NOT NULL CHECK (status IN ('PENDING', 'DONE', 'CANCELLED', 'EXHAUSTED')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_retry_task_due
    ON payments.retry_task (status, run_at ASC);

CREATE INDEX idx_retry_task_payment_id
    ON payments.retry_task (payment_id);
