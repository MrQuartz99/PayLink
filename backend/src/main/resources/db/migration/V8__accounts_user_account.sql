-- Owner: Member A (accounts module, Flyway range V1-V19)
-- One login table for every role (plan E1). username is the phone for registered customers.
CREATE TABLE accounts.user_account (
    id            UUID PRIMARY KEY,
    username      VARCHAR(60)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(10)  NOT NULL CHECK (role IN ('CUSTOMER', 'AGENT', 'SUPPORT', 'ADMIN')),
    subject_id    UUID         NOT NULL UNIQUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Credentials now live in user_account only.
ALTER TABLE accounts.customer   DROP COLUMN password_hash;
ALTER TABLE accounts.staff_user DROP COLUMN password_hash;

CREATE INDEX idx_customer_created_at ON accounts.customer (created_at DESC);
