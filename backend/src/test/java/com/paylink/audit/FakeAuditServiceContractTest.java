package com.paylink.audit;

import java.util.Comparator;
import java.util.List;

/** Runs {@link AuditServiceContract} against the in-memory fake. */
class FakeAuditServiceContractTest extends AuditServiceContract {

    private final FakeAuditService fake = new FakeAuditService();

    @Override
    protected AuditService service() {
        return fake;
    }

    @Override
    protected List<AuditEntry> fetchRecorded(String prefix) {
        return fake.entries().stream()
                .filter(entry -> entry.action().startsWith(prefix))
                .sorted(Comparator.comparing(AuditEntry::occurredAt))
                .toList();
    }
}
