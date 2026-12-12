-- Owner: Member A (accounts module, Flyway range V1-V19)
-- Customers and agents. No wallet_id column (plan D7): wallet.owner_id is the
-- single source of truth for the relation. No seed rows here: demo users move
-- to the database in #31, together with BCrypt password hashing.

CREATE TABLE accounts.customer (
    id                  UUID PRIMARY KEY,
    full_name           VARCHAR(120)  NOT NULL,
    phone               VARCHAR(20)   NOT NULL UNIQUE,
    email               VARCHAR(120)  NOT NULL UNIQUE CHECK (email = lower(email)),
    password_hash       VARCHAR(100)  NOT NULL,
    verification_level  VARCHAR(10)   NOT NULL DEFAULT 'BASIC'
                        CHECK (verification_level IN ('BASIC', 'VERIFIED')),
    blocked_until       TIMESTAMPTZ,
    created_at          TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE accounts.agent (
    id             UUID PRIMARY KEY,
    shop_name      VARCHAR(120) NOT NULL,
    terminal_code  VARCHAR(30)  NOT NULL UNIQUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
