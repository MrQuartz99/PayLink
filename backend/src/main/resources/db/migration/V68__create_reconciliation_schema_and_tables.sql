-- Owner: Member D (reconciliation module, FR-26, Hard Case 7)
-- Creates the reconciliation schema, reconciliation_report, and reconciliation_difference tables.

CREATE SCHEMA IF NOT EXISTS reconciliation;

CREATE TABLE reconciliation.reconciliation_report (
    id                       UUID         PRIMARY KEY,
    biller_code              VARCHAR(64)  NOT NULL,
    business_date            DATE         NOT NULL,
    file_name                VARCHAR(255) NOT NULL,
    total_settlement_records INT          NOT NULL CHECK (total_settlement_records >= 0),
    total_paylink_records    INT          NOT NULL CHECK (total_paylink_records >= 0),
    matched_count            INT          NOT NULL CHECK (matched_count >= 0),
    mismatch_count           INT          NOT NULL CHECK (mismatch_count >= 0),
    status                   VARCHAR(32)  NOT NULL CHECK (status IN ('MATCHED', 'DISCREPANCIES_FOUND')),
    created_at               TIMESTAMPTZ  NOT NULL DEFAULT now(),
    UNIQUE (biller_code, business_date, file_name)
);

CREATE TABLE reconciliation.reconciliation_difference (
    id               UUID           PRIMARY KEY,
    report_id        UUID           NOT NULL REFERENCES reconciliation.reconciliation_report (id) ON DELETE CASCADE,
    payment_ref      VARCHAR(80)    NOT NULL,
    biller_reference VARCHAR(120),
    difference_type  VARCHAR(32)    NOT NULL CHECK (difference_type IN (
        'MISSING_IN_PAYLINK',
        'MISSING_IN_SETTLEMENT',
        'STATUS_MISMATCH',
        'AMOUNT_MISMATCH'
    )),
    paylink_status   VARCHAR(32),
    biller_status    VARCHAR(32),
    paylink_amount   NUMERIC(19, 2),
    biller_amount    NUMERIC(19, 2),
    currency         VARCHAR(3),
    details          VARCHAR(500),
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE INDEX idx_reconciliation_report_date_biller
    ON reconciliation.reconciliation_report (business_date, biller_code);

CREATE INDEX idx_reconciliation_diff_report
    ON reconciliation.reconciliation_difference (report_id);

CREATE INDEX idx_reconciliation_diff_payment_ref
    ON reconciliation.reconciliation_difference (payment_ref);
