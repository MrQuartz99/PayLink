-- Owner: Member A (catalog module, Flyway range V1-V19)
-- Seed billers, services, and input fields; admins manage these at runtime through FR-6.

CREATE SCHEMA IF NOT EXISTS catalog;

CREATE TABLE catalog.biller (
    id         UUID PRIMARY KEY,
    code       VARCHAR(32)  NOT NULL UNIQUE,
    name       VARCHAR(100) NOT NULL,
    category   VARCHAR(20)  NOT NULL CHECK (category IN ('ELECTRICITY', 'WATER', 'MOBILE_TOPUP', 'INTERNET')),
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE catalog.biller_service (
    id         UUID PRIMARY KEY,
    biller_id  UUID           NOT NULL REFERENCES catalog.biller (id),
    code       VARCHAR(32)    NOT NULL,
    name       VARCHAR(100)   NOT NULL,
    min_amount NUMERIC(19, 2) NOT NULL,
    max_amount NUMERIC(19, 2) NOT NULL,
    active     BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ    NOT NULL DEFAULT now(),
    UNIQUE (biller_id, code),
    CHECK (min_amount > 0 AND max_amount >= min_amount)
);

CREATE TABLE catalog.service_input_field (
    id         UUID PRIMARY KEY,
    service_id UUID         NOT NULL REFERENCES catalog.biller_service (id),
    name       VARCHAR(50)  NOT NULL,
    label      VARCHAR(100) NOT NULL,
    pattern    VARCHAR(200),
    required   BOOLEAN      NOT NULL DEFAULT TRUE,
    position   INT          NOT NULL,
    UNIQUE (service_id, name)
);

-- Seed billers (fixed UUIDs shared with test fakes and frontend MSW fixtures)
INSERT INTO catalog.biller (id, code, name, category, active) VALUES
    ('11111111-0000-4000-8000-000000000001', 'ELECTROCO', 'ElectroCo', 'ELECTRICITY', TRUE),
    ('11111111-0000-4000-8000-000000000002', 'AQUACO',    'AquaCo',    'WATER',       TRUE),
    ('11111111-0000-4000-8000-000000000003', 'TOPUPNET',  'TopUpNet',  'MOBILE_TOPUP',TRUE),
    ('11111111-0000-4000-8000-000000000004', 'NETCO',     'NetCo',     'INTERNET',    TRUE);

-- Seed services (includes one disabled service to verify active-only filtering)
INSERT INTO catalog.biller_service (id, biller_id, code, name, min_amount, max_amount, active) VALUES
    ('22222222-0000-4000-8000-000000000001', '11111111-0000-4000-8000-000000000001', 'ELECTRICITY_BILL', 'Electricity Bill',      5.00, 10000.00, TRUE),
    ('22222222-0000-4000-8000-000000000002', '11111111-0000-4000-8000-000000000002', 'WATER_BILL',       'Water Bill',            5.00, 10000.00, TRUE),
    ('22222222-0000-4000-8000-000000000003', '11111111-0000-4000-8000-000000000003', 'MOBILE_TOPUP',     'Mobile Top-Up',         5.00, 10000.00, TRUE),
    ('22222222-0000-4000-8000-000000000004', '11111111-0000-4000-8000-000000000004', 'INTERNET_BILL',    'Internet Bill',         5.00, 10000.00, TRUE),
    ('22222222-0000-4000-8000-000000000005', '11111111-0000-4000-8000-000000000001', 'PREPAID_CARD',     'Prepaid Card Recharge', 5.00, 10000.00, FALSE);

-- Seed input fields per service
INSERT INTO catalog.service_input_field (id, service_id, name, label, pattern, required, position) VALUES
    ('44444444-0000-4000-8000-000000000001', '22222222-0000-4000-8000-000000000001', 'meter_number',   'Meter Number',   '^[0-9]{11}$',          TRUE, 1),
    ('44444444-0000-4000-8000-000000000002', '22222222-0000-4000-8000-000000000002', 'account_number', 'Account Number', '^[0-9]{9}$',           TRUE, 1),
    ('44444444-0000-4000-8000-000000000003', '22222222-0000-4000-8000-000000000003', 'phone_number',   'Phone Number',   '^01[0125][0-9]{8}$',   TRUE, 1),
    ('44444444-0000-4000-8000-000000000004', '22222222-0000-4000-8000-000000000004', 'subscriber_id',  'Subscriber ID',  '^[A-Z0-9]{8}$',        TRUE, 1),
    ('44444444-0000-4000-8000-000000000005', '22222222-0000-4000-8000-000000000005', 'meter_number',   'Meter Number',   '^[0-9]{11}$',          TRUE, 1);
