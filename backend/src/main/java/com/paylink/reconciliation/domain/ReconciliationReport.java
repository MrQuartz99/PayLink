package com.paylink.reconciliation.domain;

import com.paylink.reconciliation.ReportStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Domain aggregate representing a daily settlement reconciliation report for one biller. */
public record ReconciliationReport(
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
        List<ReconciliationDifference> differences) {

    public ReconciliationReport {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(billerCode, "billerCode must not be null");
        Objects.requireNonNull(businessDate, "businessDate must not be null");
        Objects.requireNonNull(fileName, "fileName must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        differences = List.copyOf(differences);
    }
}
