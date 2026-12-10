-- Owner: Member A (accounts module, Flyway range V1-V19)
-- One row per successful top-up; (wallet_id, idempotency_key) makes retries safe (plan E10).
CREATE TABLE accounts.top_up (
    id              UUID PRIMARY KEY,
    wallet_id       UUID           NOT NULL REFERENCES accounts.wallet (id),
    idempotency_key VARCHAR(64)    NOT NULL,
    amount          NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    reference       VARCHAR(60)    NOT NULL UNIQUE,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT now(),
    UNIQUE (wallet_id, idempotency_key)
);
