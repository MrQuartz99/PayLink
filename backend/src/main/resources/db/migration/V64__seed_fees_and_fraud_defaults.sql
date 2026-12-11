-- Owner: Member D (fees and fraud modules, Flyway range V60-V79)
-- Seed fee rules, tiers, promotion, and fraud settings from FR-16, FR-18, and FR-19.
-- Service and biller UUIDs match V1__catalog_schema.sql and docs/conventions.md.

INSERT INTO fees.fee_rule (id, service_id, type, fixed_amount, percentage, minimum_fee, active) VALUES
    ('77777777-0000-4000-8000-000000000001', '22222222-0000-4000-8000-000000000001', 'FIXED',      2.50, NULL,   NULL, TRUE),
    ('77777777-0000-4000-8000-000000000002', '22222222-0000-4000-8000-000000000002', 'FIXED',      2.50, NULL,   NULL, TRUE),
    ('77777777-0000-4000-8000-000000000003', '22222222-0000-4000-8000-000000000003', 'PERCENTAGE', NULL, 0.0150, 1.00, TRUE),
    ('77777777-0000-4000-8000-000000000004', '22222222-0000-4000-8000-000000000004', 'TIERED',     NULL, NULL,   NULL, TRUE);

-- NetCo Internet Bill tiers (FR-16): 2.00 EGP up to and including 200.00 EGP, 4.00 EGP above 200.00 EGP
INSERT INTO fees.fee_tier (id, fee_rule_id, up_to, fee) VALUES
    ('77777777-0000-4000-8001-000000000001', '77777777-0000-4000-8000-000000000004', 200.00, 2.00),
    ('77777777-0000-4000-8001-000000000002', '77777777-0000-4000-8000-000000000004', NULL,   4.00);

-- Sample biller-level promotion for ElectroCo (scheduled future window so baseline FR-8/FR-9 quotes remain 2.50 EGP now)
INSERT INTO fees.promotion (id, biller_id, name, starts_at, ends_at, active) VALUES
    ('88888888-0000-4000-8000-000000000001', '11111111-0000-4000-8000-000000000001', 'New Year Electricity Zero Fee Promo', '2027-01-01T00:00:00Z', '2027-01-31T23:59:59Z', TRUE);

-- Fraud limits and velocity thresholds (FR-18, FR-19)
INSERT INTO fraud.fraud_setting (key, value) VALUES
    ('single_payment_min',      '5.00'),
    ('single_payment_max',      '10000.00'),
    ('daily_limit_basic',       '5000.00'),
    ('daily_limit_verified',    '30000.00'),
    ('velocity_window_seconds', '60'),
    ('velocity_max_payments',   '5'),
    ('velocity_block_minutes',  '10');
