package com.paylink.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Contract every {@link AuditService} implementation must satisfy (plan F6, same pattern as {@code
 * WalletServiceContract}): the in-memory fake and the real JDBC service run the same tests, so
 * other modules' code behaves identically against both.
 *
 * <p>Isolation: {@code audit_log} is append-only, so rows cannot be deleted between tests. Each
 * test method runs on a fresh instance of this class, so {@link #actionPrefix} (a random marker) is
 * unique per test and subclasses read back only rows whose action starts with it. Returned entries
 * are ordered by {@code occurredAt}; the tests therefore use distinct increasing timestamps.
 */
abstract class AuditServiceContract {

    private static final Instant T1 = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant T2 = Instant.parse("2026-01-01T10:01:00Z");

    /** Unique per test method (JUnit creates a new instance per test). */
    private final String actionPrefix =
            "CONTRACT_" + UUID.randomUUID().toString().substring(0, 8) + "_";

    protected abstract AuditService service();

    /** Records read back whose action starts with {@code prefix}, ordered by occurrence time. */
    protected abstract List<AuditEntry> fetchRecorded(String prefix);

    private List<AuditEntry> recordedEntries() {
        return fetchRecorded(actionPrefix);
    }

    @Test
    void recordPreservesEveryField() {
        AuditEntry entry =
                new AuditEntry(
                        "admin",
                        "ADMIN",
                        actionPrefix + "ONE",
                        "BILLER",
                        "entity-1",
                        "a reason",
                        T1);

        service().record(entry);

        assertThat(recordedEntries()).containsExactly(entry);
    }

    @Test
    void recordKeepsMultipleEntriesSeparateAndInTimeOrder() {
        AuditEntry first =
                new AuditEntry(
                        "support", "SUPPORT", actionPrefix + "ONE", "CUSTOMER", "c-1", "first", T1);
        AuditEntry second =
                new AuditEntry("system", "SYSTEM", actionPrefix + "TWO", "WALLET", "w-1", null, T2);

        service().record(first);
        service().record(second);

        assertThat(recordedEntries()).containsExactly(first, second);
    }
}
