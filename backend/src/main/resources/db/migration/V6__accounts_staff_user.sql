-- Owner: Member A (accounts module, Flyway range V1-V19)
-- Staff users (admin / support), as in er-diagram.puml. No seed rows (#31).

CREATE TABLE accounts.staff_user (
    id            UUID PRIMARY KEY,
    full_name     VARCHAR(120) NOT NULL,
    email         VARCHAR(120) NOT NULL UNIQUE CHECK (email = lower(email)),
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(10)  NOT NULL CHECK (role IN ('ADMIN', 'SUPPORT'))
);
