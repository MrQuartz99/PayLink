package com.paylink.reconciliation.domain;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Domain repository port for persisting and querying {@link ReconciliationReport}. */
public interface ReconciliationReportRepository {

    ReconciliationReport save(ReconciliationReport report);

    Optional<ReconciliationReport> findById(UUID id);

    List<ReconciliationReport> findByFilters(LocalDate businessDate, String billerCode);

    boolean existsByBillerCodeAndBusinessDateAndFileName(
            String billerCode, LocalDate businessDate, String fileName);
}
