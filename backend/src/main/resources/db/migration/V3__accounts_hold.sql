-- Owner: Member A (accounts module, Flyway range V1-V19)
-- A hold reserves money on one wallet while a payment is in flight.
-- status moves ACTIVE -> CAPTURED or ACTIVE -> RELEASED, and never back.

CREATE TABLE accounts.hold (
    id         UUID PRIMARY KEY,
    wallet_id  UUID           NOT NULL REFERENCES accounts.wallet (id),
    amount     NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    reference  VARCHAR(60)    NOT NULL,
    status     VARCHAR(10)    NOT NULL CHECK (status IN ('ACTIVE', 'CAPTURED', 'RELEASED')),
    created_at TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE INDEX idx_hold_wallet_id ON accounts.hold (wallet_id);
