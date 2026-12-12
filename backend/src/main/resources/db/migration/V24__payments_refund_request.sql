-- Owner: Member B (payments module, Flyway range V20-V39).
-- Separate refund request for a COMPLETED payment (FR-27 / ADR-0001 decision 4).
-- Approving a refund credits the wallet without changing the original payment's COMPLETED status.

CREATE TABLE payments.refund_request (
    id              UUID         PRIMARY KEY,
    payment_id      UUID         NOT NULL UNIQUE REFERENCES payments.payment (id),
    status          VARCHAR(10)  NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'DECLINED')),
    request_reason  VARCHAR(200) NOT NULL,
    decision_reason VARCHAR(200),
    requested_by    UUID         NOT NULL,
    reviewed_by     UUID,
    requested_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    reviewed_at     TIMESTAMPTZ
);

CREATE INDEX idx_refund_request_status
    ON payments.refund_request (status, requested_at DESC);
