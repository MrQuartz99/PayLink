-- Owner: Member B (payments module, Flyway range V20-V39).
-- Core payment aggregate persisted across the 8 approved lifecycle states (Brief 2.5).

CREATE TABLE payments.payment (
    id               UUID           PRIMARY KEY,
    reference        VARCHAR(40)    NOT NULL UNIQUE,
    inquiry_id       UUID           NOT NULL REFERENCES payments.bill_inquiry (id),
    payer_wallet_id  UUID           NOT NULL,
    customer_id      UUID           NOT NULL,
    agent_id         UUID,
    service_id       UUID           NOT NULL,
    biller_code      VARCHAR(20)    NOT NULL,
    account_number   VARCHAR(60)    NOT NULL,
    bill_amount      NUMERIC(19, 2) NOT NULL CHECK (bill_amount > 0),
    fee              NUMERIC(19, 2) NOT NULL CHECK (fee >= 0),
    total            NUMERIC(19, 2) NOT NULL CHECK (total = bill_amount + fee),
    agent_commission NUMERIC(19, 2) NOT NULL DEFAULT 0.00 CHECK (agent_commission >= 0),
    commission_paid  BOOLEAN        NOT NULL DEFAULT FALSE,
    hold_id          UUID,
    status           VARCHAR(15)    NOT NULL CHECK (status IN (
        'INITIATED',
        'FUNDS_HELD',
        'SENT_TO_BILLER',
        'UNKNOWN',
        'COMPLETED',
        'FAILED',
        'REJECTED',
        'REFUNDED'
    )),
    biller_reference VARCHAR(60),
    failure_reason   TEXT,
    version          BIGINT         NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE INDEX idx_payment_customer_id
    ON payments.payment (customer_id, created_at DESC);

CREATE INDEX idx_payment_status_created_at
    ON payments.payment (status, created_at DESC);

CREATE INDEX idx_payment_biller_created_at
    ON payments.payment (biller_code, created_at DESC);

CREATE INDEX idx_payment_inquiry_id
    ON payments.payment (inquiry_id);
