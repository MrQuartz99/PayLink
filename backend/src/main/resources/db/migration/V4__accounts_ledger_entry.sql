-- Owner: Member A (accounts module, Flyway range V1-V19)
-- Append-only ledger. Every row carries two signed deltas (plan D1):
-- available = SUM(available_delta), held = SUM(held_delta).
-- The CHECK below encodes the only legal movements (plan D2).

CREATE TABLE accounts.ledger_entry (
    id              UUID PRIMARY KEY,
    wallet_id       UUID           NOT NULL REFERENCES accounts.wallet (id),
    type            VARCHAR(15)    NOT NULL,
    available_delta NUMERIC(19, 2) NOT NULL,
    held_delta      NUMERIC(19, 2) NOT NULL,
    reference       VARCHAR(60)    NOT NULL,
    hold_id         UUID           REFERENCES accounts.hold (id),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CHECK (
        (type IN ('TOP_UP', 'FEE_INCOME', 'COMMISSION', 'REFUND')
            AND available_delta > 0 AND held_delta = 0)
        OR (type = 'HOLD'
            AND available_delta < 0 AND held_delta = -available_delta AND hold_id IS NOT NULL)
        OR (type = 'CAPTURE'
            AND available_delta = 0 AND held_delta < 0 AND hold_id IS NOT NULL)
        OR (type = 'HOLD_RELEASE'
            AND available_delta > 0 AND held_delta = -available_delta AND hold_id IS NOT NULL)
    )
);

CREATE INDEX idx_ledger_entry_wallet ON accounts.ledger_entry (wallet_id, created_at DESC);

-- At most one CAPTURE and one HOLD_RELEASE per hold, even if application code had a bug (plan D6).
CREATE UNIQUE INDEX uq_ledger_entry_hold_type
    ON accounts.ledger_entry (hold_id, type) WHERE hold_id IS NOT NULL;

-- At most one final entry per hold across CAPTURE and HOLD_RELEASE together: the index
-- above allows one of each, which would let a capture+release race both commit (money
-- back to the customer AND spent at the biller, held negative). This closes that at
-- the database, independently of application-level locking/caching.
CREATE UNIQUE INDEX uq_ledger_entry_hold_final
    ON accounts.ledger_entry (hold_id)
    WHERE hold_id IS NOT NULL AND type IN ('CAPTURE', 'HOLD_RELEASE');

-- FR-5 / NFR-1: balances come from an immutable ledger.
CREATE FUNCTION accounts.reject_ledger_change() RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'ledger_entry is append-only';
END;
$$;

CREATE TRIGGER trg_ledger_entry_append_only
    BEFORE UPDATE OR DELETE ON accounts.ledger_entry
    FOR EACH ROW EXECUTE FUNCTION accounts.reject_ledger_change();
