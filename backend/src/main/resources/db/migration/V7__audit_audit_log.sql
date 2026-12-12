-- Owner: Member A (audit module, Flyway range V1-V19)
-- Append-only audit log. actor is a username or "system" (plan D12), matching
-- AuditEntry.actor; amount is nullable and set for money movements (FR-25).
-- The AuditService implementation itself is issue #32, not this migration.

CREATE SCHEMA IF NOT EXISTS audit;

CREATE TABLE audit.audit_log (
    id          UUID PRIMARY KEY,
    actor       VARCHAR(100)   NOT NULL,
    actor_role  VARCHAR(15)    NOT NULL,
    action      VARCHAR(60)    NOT NULL,
    entity_type VARCHAR(40)    NOT NULL,
    entity_id   VARCHAR(60)    NOT NULL,
    amount      NUMERIC(19, 2),
    reason      VARCHAR(200),
    occurred_at TIMESTAMPTZ    NOT NULL
);

CREATE INDEX idx_audit_log_entity ON audit.audit_log (entity_type, entity_id, occurred_at DESC);
CREATE INDEX idx_audit_log_occurred_at ON audit.audit_log (occurred_at DESC);

-- FR-25 audit records are immutable once written.
CREATE FUNCTION audit.reject_audit_change() RETURNS trigger
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'audit_log is append-only';
END;
$$;

CREATE TRIGGER trg_audit_log_append_only
    BEFORE UPDATE OR DELETE ON audit.audit_log
    FOR EACH ROW EXECUTE FUNCTION audit.reject_audit_change();
