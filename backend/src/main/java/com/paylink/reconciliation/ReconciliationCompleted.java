package com.paylink.reconciliation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Published after a settlement reconciliation report is saved (public API of reconciliation). */
public record ReconciliationCompleted(
        UUID reportId,
        String billerCode,
        LocalDate businessDate,
        int differenceCount,
        Instant occurredAt) {}
