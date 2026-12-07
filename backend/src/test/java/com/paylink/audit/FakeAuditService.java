package com.paylink.audit;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe in-memory fake: this fake mirrors the real behaviour of {@link AuditService}; the
 * owner (Member A) keeps it in sync.
 */
public class FakeAuditService implements AuditService {

    private final List<AuditEntry> entries = new CopyOnWriteArrayList<>();

    @Override
    public void record(AuditEntry entry) {
        entries.add(entry);
    }

    public List<AuditEntry> entries() {
        return List.copyOf(entries);
    }

    public void clear() {
        entries.clear();
    }
}
