-- Owner: Member A (catalog module, Flyway range V1-V19)
-- FR-6: admins edit billers and services; updated_at feeds AdminBillerDetailDto.
ALTER TABLE catalog.biller         ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
ALTER TABLE catalog.biller_service ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();

CREATE INDEX idx_biller_lower_name ON catalog.biller (lower(name));
