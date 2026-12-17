package com.paylink.audit.application;

import com.paylink.audit.AuditEntry;
import com.paylink.audit.AuditService;
import org.springframework.stereotype.Service;

/**
 * Real {@link AuditService} (plan F1): inserts one {@code audit.audit_log} row per {@link
 * AuditEntry}, with {@code amount} null (the public API carries no amount). Money amounts are
 * written by {@link AuditEventListener} through the same {@link AuditWriter}.
 */
@Service
public class JdbcAuditService implements AuditService {

    private final AuditWriter writer;

    public JdbcAuditService(AuditWriter writer) {
        this.writer = writer;
    }

    @Override
    public void record(AuditEntry entry) {
        writer.write(entry, null);
    }
}
