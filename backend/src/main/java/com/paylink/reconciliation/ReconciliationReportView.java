package com.paylink.reconciliation;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Public API projection of a daily reconciliation report and its recorded differences (FR-26). */
public record ReconciliationReportView(
        UUID id,
        String billerCode,
        LocalDate businessDate,
        String fileName,
        int totalSettlementRecords,
        int totalPaylinkRecords,
        int matchedCount,
        int mismatchCount,
        ReportStatus status,
        Instant createdAt,
        List<ReconciliationDifferenceView> differences) {}
