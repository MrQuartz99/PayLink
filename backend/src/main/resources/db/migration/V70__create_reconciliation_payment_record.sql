-- Owner: Member D (reconciliation module, issue #94)
-- Reconciliation's own read model of payments, fed by PaymentCompleted / PaymentFailed /
-- PaymentRefunded events. One row per payment reference; status and amount are overwritten on
-- each event, so the row always shows the latest status seen.

CREATE TABLE reconciliation.payment_record (
    payment_ref   VARCHAR(80)    PRIMARY KEY,
    biller_code   VARCHAR(64)    NOT NULL,
    amount        NUMERIC(19, 2) NOT NULL CHECK (amount >= 0),
    currency      VARCHAR(3)     NOT NULL,
    status        VARCHAR(32)    NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL,
    occurred_at   TIMESTAMPTZ    NOT NULL,
    updated_at    TIMESTAMPTZ    NOT NULL
);

CREATE INDEX idx_reconciliation_payment_record_created
    ON reconciliation.payment_record (created_at);

CREATE INDEX idx_reconciliation_payment_record_biller
    ON reconciliation.payment_record (biller_code);
