package com.paylink.reconciliation.persistence;

import com.paylink.reconciliation.domain.ReconciliationDifference;
import com.paylink.reconciliation.domain.ReconciliationReport;
import com.paylink.reconciliation.domain.ReconciliationReportRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** JPA adapter implementing {@link ReconciliationReportRepository}. */
@Repository
public class JpaReconciliationReportRepositoryAdapter implements ReconciliationReportRepository {

    private final ReconciliationReportJpaRepository jpaRepository;

    public JpaReconciliationReportRepositoryAdapter(
            ReconciliationReportJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public ReconciliationReport save(ReconciliationReport report) {
        ReconciliationReportEntity entity =
                new ReconciliationReportEntity(
                        report.id(),
                        report.billerCode(),
                        report.businessDate(),
                        report.fileName(),
                        report.totalSettlementRecords(),
                        report.totalPaylinkRecords(),
                        report.matchedCount(),
                        report.mismatchCount(),
                        report.status(),
                        report.createdAt());
        for (ReconciliationDifference diff : report.differences()) {
            entity.addDifference(
                    new ReconciliationDifferenceEntity(
                            diff.id(),
                            diff.paymentRef(),
                            diff.billerReference(),
                            diff.differenceType(),
                            diff.paylinkStatus(),
                            diff.billerStatus(),
                            diff.paylinkAmount(),
                            diff.billerAmount(),
                            diff.currency(),
                            diff.details(),
                            diff.createdAt()));
        }
        ReconciliationReportEntity saved = jpaRepository.save(entity);
        return toDomain(saved);
    }

    @Override
    public Optional<ReconciliationReport> findById(UUID id) {
        return jpaRepository
                .findWithDifferencesById(id)
                .map(JpaReconciliationReportRepositoryAdapter::toDomain);
    }

    @Override
    public List<ReconciliationReport> findByFilters(LocalDate businessDate, String billerCode) {
        String normalizedBiller =
                (billerCode == null || billerCode.isBlank())
                        ? null
                        : billerCode.trim().toUpperCase(Locale.ROOT);
        List<ReconciliationReportEntity> entities;
        if (businessDate != null && normalizedBiller != null) {
            entities =
                    jpaRepository
                            .findByBusinessDateAndBillerCodeOrderByBusinessDateDescCreatedAtDesc(
                                    businessDate, normalizedBiller);
        } else if (businessDate != null) {
            entities =
                    jpaRepository.findByBusinessDateOrderByBusinessDateDescCreatedAtDesc(
                            businessDate);
        } else if (normalizedBiller != null) {
            entities =
                    jpaRepository.findByBillerCodeOrderByBusinessDateDescCreatedAtDesc(
                            normalizedBiller);
        } else {
            entities = jpaRepository.findAllByOrderByBusinessDateDescCreatedAtDesc();
        }
        return entities.stream().map(JpaReconciliationReportRepositoryAdapter::toDomain).toList();
    }

    @Override
    public boolean existsByBillerCodeAndBusinessDateAndFileName(
            String billerCode, LocalDate businessDate, String fileName) {
        return jpaRepository.existsByBillerCodeAndBusinessDateAndFileName(
                billerCode, businessDate, fileName);
    }

    private static ReconciliationReport toDomain(ReconciliationReportEntity entity) {
        List<ReconciliationDifference> diffs =
                entity.getDifferences().stream()
                        .map(
                                d ->
                                        new ReconciliationDifference(
                                                d.getId(),
                                                d.getPaymentRef(),
                                                d.getBillerReference(),
                                                d.getDifferenceType(),
                                                d.getPaylinkStatus(),
                                                d.getBillerStatus(),
                                                d.getPaylinkAmount(),
                                                d.getBillerAmount(),
                                                d.getCurrency(),
                                                d.getDetails(),
                                                d.getCreatedAt()))
                        .toList();
        return new ReconciliationReport(
                entity.getId(),
                entity.getBillerCode(),
                entity.getBusinessDate(),
                entity.getFileName(),
                entity.getTotalSettlementRecords(),
                entity.getTotalPaylinkRecords(),
                entity.getMatchedCount(),
                entity.getMismatchCount(),
                entity.getStatus(),
                entity.getCreatedAt(),
                diffs);
    }
}
