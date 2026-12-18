package com.paylink.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.payments.PaymentCompleted;
import com.paylink.payments.PaymentFailed;
import com.paylink.payments.PaymentRefunded;
import com.paylink.payments.PaymentSentToBiller;
import com.paylink.payments.PaymentStatus;
import com.paylink.payments.PaymentUnknown;
import com.paylink.reconciliation.application.NightlyReconciliationJob;
import com.paylink.reconciliation.application.PaymentEventRecorder;
import com.paylink.reconciliation.application.ReconciliationProperties;
import com.paylink.reconciliation.application.ReconciliationServiceImpl;
import com.paylink.reconciliation.application.SettlementCsvParser;
import com.paylink.reconciliation.domain.ReconciliationReport;
import com.paylink.reconciliation.domain.ReconciliationReportRepository;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ReconciliationServiceImplTest {

    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 12, 8);
    private static final Instant CREATED_AT = Instant.parse("2026-12-08T10:00:00Z");

    private InMemoryPaymentRecordRepository paymentRecords;
    private PaymentEventRecorder recorder;
    private InMemoryReportRepository reportRepository;
    private List<Object> publishedEvents;
    private ReconciliationServiceImpl service;

    @BeforeEach
    void setUp() {
        paymentRecords = new InMemoryPaymentRecordRepository();
        Clock clock = Clock.fixed(Instant.parse("2026-12-09T02:00:00Z"), ZoneOffset.UTC);
        recorder = new PaymentEventRecorder(paymentRecords, clock);
        reportRepository = new InMemoryReportRepository();
        publishedEvents = new ArrayList<>();
        service =
                new ReconciliationServiceImpl(
                        new SettlementCsvParser(),
                        paymentRecords,
                        reportRepository,
                        clock,
                        event -> publishedEvents.add(event));
    }

    @Test
    void reconciliationCompletedIsPublishedAfterReportIsSaved() {
        recordPayment("PAY-1", "ELECTROCO", "350.00", PaymentStatus.COMPLETED);
        String csv =
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-1,ELC-1,12345,350.00,EGP,SETTLED,2026-12-08T10:15:02Z\n"
                        + "PAY-GONE,ELC-2,999,10.00,EGP,SETTLED,2026-12-08T10:15:02Z\n";

        ReconciliationReportView report =
                service.reconcile(
                        "electroco",
                        BUSINESS_DATE,
                        "electroco-2026-12-08.csv",
                        new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(publishedEvents)
                .singleElement()
                .isEqualTo(
                        new ReconciliationCompleted(
                                report.id(), "ELECTROCO", BUSINESS_DATE, 1, report.createdAt()));
        assertThat(reportRepository.findById(report.id())).isPresent();
    }

    private void recordPayment(
            String reference, String billerCode, String amount, PaymentStatus status) {
        recordPayment(reference, billerCode, amount, status, CREATED_AT);
    }

    /** Feeds the payment event that the payments module would publish for this status. */
    private void recordPayment(
            String reference,
            String billerCode,
            String amount,
            PaymentStatus status,
            Instant occurredAt) {
        UUID paymentId = UUID.randomUUID();
        Money bill = Money.of(amount);
        Money fee = Money.of("2.50");
        Money total = Money.of(bill.amount().add(fee.amount()));
        switch (status) {
            case COMPLETED ->
                    recorder.onPaymentCompleted(
                            new PaymentCompleted(
                                    reference,
                                    paymentId,
                                    UUID.randomUUID(),
                                    null,
                                    billerCode,
                                    bill,
                                    fee,
                                    total,
                                    occurredAt));
            case FAILED ->
                    recorder.onPaymentFailed(
                            new PaymentFailed(
                                    reference,
                                    paymentId,
                                    UUID.randomUUID(),
                                    null,
                                    billerCode,
                                    bill,
                                    fee,
                                    total,
                                    "declined",
                                    occurredAt));
            case REFUNDED ->
                    recorder.onPaymentRefunded(
                            new PaymentRefunded(
                                    reference,
                                    paymentId,
                                    UUID.randomUUID(),
                                    null,
                                    billerCode,
                                    bill,
                                    fee,
                                    total,
                                    occurredAt));
            case SENT_TO_BILLER ->
                    recorder.onPaymentSentToBiller(
                            new PaymentSentToBiller(
                                    reference,
                                    paymentId,
                                    UUID.randomUUID(),
                                    null,
                                    billerCode,
                                    bill,
                                    fee,
                                    total,
                                    occurredAt));
            case UNKNOWN ->
                    recorder.onPaymentUnknown(
                            new PaymentUnknown(
                                    reference,
                                    paymentId,
                                    UUID.randomUUID(),
                                    null,
                                    billerCode,
                                    bill,
                                    fee,
                                    total,
                                    "no answer",
                                    occurredAt));
            default ->
                    throw new IllegalArgumentException(
                            "No payment event is published for status " + status);
        }
    }

    @Test
    void unknownAndSentToBillerPaymentsAreExpectedInTheSettlementFile() {
        recordPayment("PAY-UNKNOWN", "ELECTROCO", "150.00", PaymentStatus.UNKNOWN);
        recordPayment("PAY-SENT", "ELECTROCO", "250.00", PaymentStatus.SENT_TO_BILLER);
        recordPayment("PAY-UNKNOWN-SETTLED", "ELECTROCO", "350.00", PaymentStatus.UNKNOWN);
        String csv =
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-UNKNOWN-SETTLED,ELC-9,999,350.00,EGP,SETTLED,2026-12-08T10:00:00Z\n";

        ReconciliationReportView report =
                service.reconcile(
                        "ELECTROCO",
                        BUSINESS_DATE,
                        "electroco-2026-12-08.csv",
                        new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(report.differences())
                .extracting(
                        ReconciliationDifferenceView::paymentRef,
                        ReconciliationDifferenceView::differenceType)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(
                                "PAY-UNKNOWN", DifferenceType.MISSING_IN_SETTLEMENT),
                        org.assertj.core.groups.Tuple.tuple(
                                "PAY-SENT", DifferenceType.MISSING_IN_SETTLEMENT),
                        org.assertj.core.groups.Tuple.tuple(
                                "PAY-UNKNOWN-SETTLED", DifferenceType.STATUS_MISMATCH));
    }

    @Test
    void matchedPaymentsProduceCleanReport() {
        recordPayment("PAY-1", "ELECTROCO", "350.00", PaymentStatus.COMPLETED);
        String csv =
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-1,ELC-1,12345,350.00,EGP,SETTLED,2026-12-08T10:15:02Z\n";

        ReconciliationReportView report =
                service.reconcile(
                        "ELECTROCO",
                        BUSINESS_DATE,
                        "electroco-2026-12-08.csv",
                        new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(report.status()).isEqualTo(ReportStatus.MATCHED);
        assertThat(report.matchedCount()).isEqualTo(1);
        assertThat(report.mismatchCount()).isZero();
        assertThat(report.differences()).isEmpty();
    }

    @Test
    void detectsAllFourDifferenceTypes() {
        recordPayment("PAY-MATCH", "ELECTROCO", "100.00", PaymentStatus.COMPLETED);
        recordPayment("PAY-STATUS-BAD", "ELECTROCO", "200.00", PaymentStatus.FAILED);
        recordPayment("PAY-AMOUNT-BAD", "ELECTROCO", "300.00", PaymentStatus.COMPLETED);
        recordPayment("PAY-MISSING-CSV", "ELECTROCO", "400.00", PaymentStatus.COMPLETED);

        String csv =
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-MATCH,ELC-1,111,100.00,EGP,SETTLED,2026-12-08T10:00:00Z\n"
                        + "PAY-STATUS-BAD,ELC-2,222,200.00,EGP,SETTLED,2026-12-08T11:00:00Z\n"
                        + "PAY-AMOUNT-BAD,ELC-3,333,350.00,EGP,SETTLED,2026-12-08T12:00:00Z\n"
                        + "PAY-MISSING-PL,ELC-4,444,500.00,EGP,SETTLED,2026-12-08T13:00:00Z\n";

        ReconciliationReportView report =
                service.reconcile(
                        "ELECTROCO",
                        BUSINESS_DATE,
                        "electroco-2026-12-08.csv",
                        new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(report.status()).isEqualTo(ReportStatus.DISCREPANCIES_FOUND);
        assertThat(report.matchedCount()).isEqualTo(1);
        assertThat(report.mismatchCount()).isEqualTo(4);
        assertThat(report.differences())
                .extracting(
                        ReconciliationDifferenceView::paymentRef,
                        ReconciliationDifferenceView::differenceType)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple(
                                "PAY-STATUS-BAD", DifferenceType.STATUS_MISMATCH),
                        org.assertj.core.groups.Tuple.tuple(
                                "PAY-AMOUNT-BAD", DifferenceType.AMOUNT_MISMATCH),
                        org.assertj.core.groups.Tuple.tuple(
                                "PAY-MISSING-PL", DifferenceType.MISSING_IN_PAYLINK),
                        org.assertj.core.groups.Tuple.tuple(
                                "PAY-MISSING-CSV", DifferenceType.MISSING_IN_SETTLEMENT));
    }

    @Test
    void nightlyJobScansDirectoryAndProcessesYesterdayFiles(@TempDir Path tempDir)
            throws Exception {
        recordPayment("PAY-JOB-1", "ELECTROCO", "350.00", PaymentStatus.COMPLETED);
        Path csvFile = tempDir.resolve("electroco-2026-12-08.csv");
        Files.writeString(
                csvFile,
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-JOB-1,ELC-9,123,350.00,EGP,SETTLED,2026-12-08T10:00:00Z\n",
                StandardCharsets.UTF_8);

        NightlyReconciliationJob job =
                new NightlyReconciliationJob(
                        new ReconciliationProperties("0 0 2 * * *", tempDir.toString()),
                        service,
                        Clock.fixed(Instant.parse("2026-12-09T02:00:00Z"), ZoneOffset.UTC));

        job.runNightlyReconciliation();

        List<ReconciliationReportView> reports = service.findReports(BUSINESS_DATE, "ELECTROCO");
        assertThat(reports).hasSize(1);
        assertThat(reports.get(0).status()).isEqualTo(ReportStatus.MATCHED);
        assertThat(reports.get(0).matchedCount()).isEqualTo(1);

        // Re-running the job with the same already-reconciled file skips cleanly without error.
        job.runNightlyReconciliation();
        assertThat(service.findReports(BUSINESS_DATE, "ELECTROCO")).hasSize(1);
    }

    @Test
    void duplicateReconcileThrowsConflict() {
        recordPayment("PAY-1", "ELECTROCO", "350.00", PaymentStatus.COMPLETED);
        String csv =
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-1,ELC-1,12345,350.00,EGP,SETTLED,2026-12-08T10:15:02Z\n";

        service.reconcile(
                "ELECTROCO",
                BUSINESS_DATE,
                "electroco-2026-12-08.csv",
                new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThatThrownBy(
                        () ->
                                service.reconcile(
                                        "electroco",
                                        BUSINESS_DATE,
                                        "electroco-2026-12-08.csv",
                                        new ByteArrayInputStream(
                                                csv.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void fallbackFindByReferenceIgnoresPaymentsFromOtherBillers() {
        // Payment belongs to AQUACO on an earlier day, not ELECTROCO.
        recordPayment(
                "PAY-OTHER-BILLER",
                "AQUACO",
                "100.00",
                PaymentStatus.COMPLETED,
                CREATED_AT.minusSeconds(86_400 * 2L));

        String csv =
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-OTHER-BILLER,ELC-99,111,100.00,EGP,SETTLED,2026-12-08T10:00:00Z\n";

        ReconciliationReportView report =
                service.reconcile(
                        "ELECTROCO",
                        BUSINESS_DATE,
                        "electroco-2026-12-08.csv",
                        new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(report.status()).isEqualTo(ReportStatus.DISCREPANCIES_FOUND);
        assertThat(report.differences())
                .singleElement()
                .extracting(ReconciliationDifferenceView::differenceType)
                .isEqualTo(DifferenceType.MISSING_IN_PAYLINK);
    }

    static final class InMemoryReportRepository implements ReconciliationReportRepository {

        private final Map<UUID, ReconciliationReport> store = new ConcurrentHashMap<>();

        @Override
        public ReconciliationReport save(ReconciliationReport report) {
            store.put(report.id(), report);
            return report;
        }

        @Override
        public Optional<ReconciliationReport> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public List<ReconciliationReport> findByFilters(LocalDate businessDate, String billerCode) {
            return store.values().stream()
                    .filter(r -> businessDate == null || r.businessDate().equals(businessDate))
                    .filter(
                            r ->
                                    billerCode == null
                                            || billerCode.isBlank()
                                            || r.billerCode().equalsIgnoreCase(billerCode))
                    .toList();
        }

        @Override
        public boolean existsByBillerCodeAndBusinessDateAndFileName(
                String billerCode, LocalDate businessDate, String fileName) {
            return store.values().stream()
                    .anyMatch(
                            r ->
                                    r.billerCode().equalsIgnoreCase(billerCode)
                                            && r.businessDate().equals(businessDate)
                                            && r.fileName().equals(fileName));
        }
    }
}
