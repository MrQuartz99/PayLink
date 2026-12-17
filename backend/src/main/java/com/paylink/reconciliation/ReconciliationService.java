package com.paylink.reconciliation;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public API of the {@code reconciliation} module (FR-26). */
public interface ReconciliationService {

    /**
     * Imports a biller's settlement CSV stream for a given business date, compares against PayLink
     * payments, persists the report and any differences without mutating payment state.
     */
    ReconciliationReportView reconcile(
            String billerCode, LocalDate businessDate, String fileName, InputStream csvStream);

    Optional<ReconciliationReportView> findReportById(UUID reportId);

    List<ReconciliationReportView> findReports(LocalDate businessDate, String billerCode);
}
