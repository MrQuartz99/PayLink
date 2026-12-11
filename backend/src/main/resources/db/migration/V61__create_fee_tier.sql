-- Owner: Member D (fees module, Flyway range V60-V79)
-- Tiered fee brackets per fee_rule; NULL up_to represents the unbounded top tier (FR-16, FR-24).

CREATE TABLE fees.fee_tier (
    id          UUID           PRIMARY KEY,
    fee_rule_id UUID           NOT NULL REFERENCES fees.fee_rule (id) ON DELETE CASCADE,
    up_to       NUMERIC(19, 2) CHECK (up_to IS NULL OR up_to > 0),
    fee         NUMERIC(19, 2) NOT NULL CHECK (fee >= 0),
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT now(),
    UNIQUE (fee_rule_id, up_to)
);

CREATE UNIQUE INDEX uq_fee_tier_unbounded_per_rule
    ON fees.fee_tier (fee_rule_id)
    WHERE up_to IS NULL;
