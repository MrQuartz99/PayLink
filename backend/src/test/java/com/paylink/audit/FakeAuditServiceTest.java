package com.paylink.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

// TODO(Member A): extend AuditServiceContract
class FakeAuditServiceTest {

    @Test
    void recordsAndClearsEntries() {
        FakeAuditService audit = new FakeAuditService();
        audit.record(
                new AuditEntry(
                        "admin",
                        "ADMIN",
                        "DISABLE_BILLER",
                        "BILLER",
                        "ELECTROCO",
                        "maintenance",
                        Instant.now()));

        assertThat(audit.entries()).hasSize(1);
        audit.clear();
        assertThat(audit.entries()).isEmpty();
    }
}
