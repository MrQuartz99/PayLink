-- Owner: Member A (accounts module, Flyway range V1-V19)
-- One wallet per owner. There is no balance column: available and held are
-- always SUM()s over ledger_entry (balances are derived, never stored).

CREATE SCHEMA IF NOT EXISTS accounts;

CREATE TABLE accounts.wallet (
    id         UUID PRIMARY KEY,
    owner_id   UUID        NOT NULL UNIQUE,
    owner_type VARCHAR(15) NOT NULL CHECK (owner_type IN ('CUSTOMER', 'AGENT', 'PAYLINK_FEES')),
    currency   CHAR(3)     NOT NULL DEFAULT 'EGP' CHECK (currency = 'EGP'),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- PayLink's own wallet for FEE_INCOME credits (fixed ids, plan D8).
INSERT INTO accounts.wallet (id, owner_id, owner_type)
VALUES ('00000000-0000-4000-8000-0000000000ff', '00000000-0000-4000-8000-0000000000fe', 'PAYLINK_FEES');
