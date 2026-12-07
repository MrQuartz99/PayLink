package com.paylink.audit;

/** Public API for recording append-only audit trail entries. */
public interface AuditService {

    void record(AuditEntry entry);
}
