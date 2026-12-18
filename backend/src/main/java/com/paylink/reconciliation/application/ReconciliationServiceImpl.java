package com.paylink.reconciliation.application;

import com.paylink.payments.PaymentStatus;
import com.paylink.reconciliation.DifferenceType;
import com.paylink.reconciliation.ReconciliationCompleted;
import com.paylink.reconciliation.ReconciliationDifferenceView;
import com.paylink.reconciliation.ReconciliationReportView;
import com.paylink.reconciliation.ReconciliationService;
import com.paylink.reconciliation.ReportStatus;
import com.paylink.reconciliation.domain.PaymentRecord;
import com.paylink.reconciliation.domain.PaymentRecordRepository;
import com.paylink.reconciliation.domain.ReconciliationDifference;
import com.paylink.reconciliation.domain.ReconciliationReport;
import com.paylink.reconciliation.domain.ReconciliationReportRepository;
import com.paylink.reconciliation.domain.SettlementRecord;
import com.paylink.reconciliation.domain.SettlementStatus;
import com.paylink.shared.ConflictException;
import java.io.InputStream;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Compares nightly biller settlement CSV files against the payment records that reconciliation
 * builds from payment events (FR-26) and flags discrepancies without mutating payment state or
 * auto-refunding (Hard Case 7).
 */
@Service
public class ReconciliationServiceImpl implements ReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationServiceImpl.class);

    private final SettlementCsvParser csvParser;
    private final PaymentRecordRepository paymentRecords;
    private final ApplicationEventPublisher eventPublisher;
    private final ReconciliationReportRepository reportRepository;
    private final Clock clock;

    public ReconciliationServiceImpl(
            SettlementCsvParser csvParser,
            PaymentRecordRepository paymentRecords,
            ReconciliationReportRepository reportRepository,
            Clock clock,
            ApplicationEventPublisher eventPublisher) {
        this.csvParser = csvParser;
        this.paymentRecords = paymentRecords;
        this.eventPublisher = eventPublisher;
        this.reportRepository = reportRepository;
        this.clock = clock;
    }

    @Override
    @Transactional
    public ReconciliationReportView reconcile(
            String billerCode, LocalDate businessDate, String fileName, InputStream csvStream) {
        Objects.requireNonNull(billerCode, "billerCode must not be null");
        Objects.requireNonNull(businessDate, "businessDate must not be null");
        Objects.requireNonNull(fileName, "fileName must not be null");

        String normalizedBiller = billerCode.trim().toUpperCase(Locale.ROOT);
        String normalizedFileName = fileName.trim();
        if (reportRepository.existsByBillerCodeAndBusinessDateAndFileName(
                normalizedBiller, businessDate, normalizedFileName)) {
            throw new ConflictException(
                    "RECONCILIATION_ALREADY_EXISTS",
                    "Reconciliation report already exists for biller="
                            + normalizedBiller
                            + ", businessDate="
                            + businessDate
                            + ", fileName="
                            + normalizedFileName);
        }
        List<SettlementRecord> settlementRecords = csvParser.parse(csvStream);

        Instant startOfDay = businessDate.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant endOfDay = businessDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        List<PaymentRecord> dayPayments =
                paymentRecords.findCreatedBetween(startOfDay, endOfDay).stream()
                        .filter(p -> normalizedBiller.equalsIgnoreCase(p.billerCode()))
                        .toList();

        Map<String, PaymentRecord> paylinkByRef = new LinkedHashMap<>();
        for (PaymentRecord payment : dayPayments) {
            paylinkByRef.put(payment.paymentRef(), payment);
        }

        Instant now = clock.instant();
        List<ReconciliationDifference> differences = new ArrayList<>();
        Set<String> seenInSettlement = new HashSet<>();
        int matchedCount = 0;

        for (SettlementRecord record : settlementRecords) {
            seenInSettlement.add(record.paymentRef());
            PaymentRecord payment =
                    resolvePayment(record.paymentRef(), normalizedBiller, paylinkByRef);
            if (payment == null) {
                differences.add(
                        new ReconciliationDifference(
                                UUID.randomUUID(),
                                record.paymentRef(),
                                record.billerReference(),
                                DifferenceType.MISSING_IN_PAYLINK,
                                null,
                                record.status().name(),
                                null,
                                record.amount(),
                                record.currency(),
                                "Settlement row not found in PayLink",
                                now));
                continue;
            }

            if (!statusesMatch(record.status(), payment.status())) {
                differences.add(
                        new ReconciliationDifference(
                                UUID.randomUUID(),
                                record.paymentRef(),
                                record.billerReference(),
                                DifferenceType.STATUS_MISMATCH,
                                payment.status().name(),
                                record.status().name(),
                                payment.amount(),
                                record.amount(),
                                record.currency(),
                                "PayLink status "
                                        + payment.status()
                                        + " disagrees with biller status "
                                        + record.status(),
                                now));
                continue;
            }

            boolean amountDiffers =
                    record.amount().compareTo(payment.amount()) != 0
                            || !record.currency().equalsIgnoreCase(payment.currency());
            if (amountDiffers) {
                differences.add(
                        new ReconciliationDifference(
                                UUID.randomUUID(),
                                record.paymentRef(),
                                record.billerReference(),
                                DifferenceType.AMOUNT_MISMATCH,
                                payment.status().name(),
                                record.status().name(),
                                payment.amount(),
                                record.amount(),
                                record.currency(),
                                "Amount/currency mismatch: PayLink="
                                        + payment.amount()
                                        + " "
                                        + payment.currency()
                                        + ", Biller="
                                        + record.amount()
                                        + " "
                                        + record.currency(),
                                now));
                continue;
            }

            matchedCount++;
        }

        for (PaymentRecord payment : dayPayments) {
            if (!seenInSettlement.contains(payment.paymentRef())
                    && expectsSettlementEntry(payment.status())) {
                differences.add(
                        new ReconciliationDifference(
                                UUID.randomUUID(),
                                payment.paymentRef(),
                                null,
                                DifferenceType.MISSING_IN_SETTLEMENT,
                                payment.status().name(),
                                null,
                                payment.amount(),
                                null,
                                payment.currency(),
                                "PayLink payment in status "
                                        + payment.status()
                                        + " missing from biller settlement file",
                                now));
            }
        }

        ReportStatus reportStatus =
                differences.isEmpty() ? ReportStatus.MATCHED : ReportStatus.DISCREPANCIES_FOUND;

        ReconciliationReport report =
                new ReconciliationReport(
                        UUID.randomUUID(),
                        normalizedBiller,
                        businessDate,
                        normalizedFileName,
                        settlementRecords.size(),
                        dayPayments.size(),
                        matchedCount,
                        differences.size(),
                        reportStatus,
                        now,
                        differences);

        ReconciliationReport saved = reportRepository.save(report);
        eventPublisher.publishEvent(
                new ReconciliationCompleted(
                        saved.id(), normalizedBiller, businessDate, differences.size(), now));
        log.info(
                "Reconciliation completed for biller={} date={} file={}: matched={}, mismatches={}",
                normalizedBiller,
                businessDate,
                fileName,
                matchedCount,
                differences.size());
        return toView(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ReconciliationReportView> findReportById(UUID reportId) {
        Objects.requireNonNull(reportId, "reportId must not be null");
        return reportRepository.findById(reportId).map(ReconciliationServiceImpl::toView);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReconciliationReportView> findReports(LocalDate businessDate, String billerCode) {
        return reportRepository.findByFilters(businessDate, billerCode).stream()
                .map(ReconciliationServiceImpl::toView)
                .toList();
    }

    private PaymentRecord resolvePayment(
            String paymentRef, String normalizedBiller, Map<String, PaymentRecord> paylinkByRef) {
        PaymentRecord inDay = paylinkByRef.get(paymentRef);
        if (inDay != null) {
            return inDay;
        }
        return paymentRecords
                .findByPaymentRef(paymentRef)
                .filter(p -> normalizedBiller.equalsIgnoreCase(p.billerCode()))
                .orElse(null);
    }

    private static boolean statusesMatch(
            SettlementStatus billerStatus, PaymentStatus paylinkStatus) {
        return switch (billerStatus) {
            case SETTLED -> paylinkStatus == PaymentStatus.COMPLETED;
            case FAILED ->
                    paylinkStatus == PaymentStatus.FAILED
                            || paylinkStatus == PaymentStatus.REJECTED
                            || paylinkStatus == PaymentStatus.REFUNDED;
        };
    }

    private static boolean expectsSettlementEntry(PaymentStatus status) {
        return status == PaymentStatus.COMPLETED
                || status == PaymentStatus.UNKNOWN
                || status == PaymentStatus.SENT_TO_BILLER;
    }

    private static ReconciliationReportView toView(ReconciliationReport report) {
        List<ReconciliationDifferenceView> diffViews =
                report.differences().stream()
                        .map(
                                d ->
                                        new ReconciliationDifferenceView(
                                                d.id(),
                                                d.paymentRef(),
                                                d.billerReference(),
                                                d.differenceType(),
                                                d.paylinkStatus(),
                                                d.billerStatus(),
                                                d.paylinkAmount(),
                                                d.billerAmount(),
                                                d.currency(),
                                                d.details(),
                                                d.createdAt()))
                        .toList();
        return new ReconciliationReportView(
                report.id(),
                report.billerCode(),
                report.businessDate(),
                report.fileName(),
                report.totalSettlementRecords(),
                report.totalPaylinkRecords(),
                report.matchedCount(),
                report.mismatchCount(),
                report.status(),
                report.createdAt(),
                diffViews);
    }
}
