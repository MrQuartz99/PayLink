package com.paylink.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.payments.PaymentFailed;
import com.paylink.payments.PaymentStatus;
import com.paylink.reconciliation.application.PaymentEventRecorder;
import com.paylink.reconciliation.application.ReconciliationServiceImpl;
import com.paylink.reconciliation.application.SettlementCsvParser;
import com.paylink.reconciliation.domain.PaymentRecord;
import com.paylink.shared.Money;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * Hard Case 7 (Brief section 2.7 / FR-26): Biller settlement CSV reports a payment as {@code
 * SETTLED} while PayLink has it recorded as {@code FAILED}. Reconciliation must flag {@code
 * STATUS_MISMATCH} in the report for support review without mutating the payment state or
 * auto-refunding.
 */
class HardCase7_SettlementMismatchTest {

    @Test
    void settlementSaysSettledWhilePayLinkHasFailedFlagsStatusMismatchWithoutMutatingPayment() {
        InMemoryPaymentRecordRepository paymentRecords = new InMemoryPaymentRecordRepository();
        ReconciliationServiceImplTest.InMemoryReportRepository reportRepository =
                new ReconciliationServiceImplTest.InMemoryReportRepository();
        Clock clock = Clock.fixed(Instant.parse("2026-12-09T02:00:00Z"), ZoneOffset.UTC);
        ReconciliationServiceImpl reconciliationService =
                new ReconciliationServiceImpl(
                        new SettlementCsvParser(),
                        paymentRecords,
                        reportRepository,
                        clock,
                        event -> {});

        // PayLink's payment fails; reconciliation learns of it from the payment event.
        Instant paymentTime = Instant.parse("2026-12-08T14:20:00Z");
        new PaymentEventRecorder(paymentRecords, clock)
                .onPaymentFailed(
                        new PaymentFailed(
                                "PAY-20261208-0099",
                                UUID.randomUUID(),
                                UUID.randomUUID(),
                                null,
                                "ELECTROCO",
                                Money.of("420.00"),
                                Money.of("2.50"),
                                Money.of("422.50"),
                                "Biller timeout",
                                paymentTime));

        String csv =
                "payment_ref,biller_reference,meter_number,amount,currency,status,settled_at\n"
                        + "PAY-20261208-0099,ELC-TXN-992199,12345678902,420.00,EGP,SETTLED,2026-12-08T14:22:10Z\n";

        ReconciliationReportView report =
                reconciliationService.reconcile(
                        "ELECTROCO",
                        LocalDate.of(2026, 12, 8),
                        "electroco-2026-12-08.csv",
                        new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8)));

        assertThat(report.status()).isEqualTo(ReportStatus.DISCREPANCIES_FOUND);
        assertThat(report.matchedCount()).isZero();
        assertThat(report.mismatchCount()).isEqualTo(1);
        assertThat(report.differences()).hasSize(1);

        ReconciliationDifferenceView diff = report.differences().get(0);
        assertThat(diff.paymentRef()).isEqualTo("PAY-20261208-0099");
        assertThat(diff.billerReference()).isEqualTo("ELC-TXN-992199");
        assertThat(diff.differenceType()).isEqualTo(DifferenceType.STATUS_MISMATCH);
        assertThat(diff.paylinkStatus()).isEqualTo("FAILED");
        assertThat(diff.billerStatus()).isEqualTo("SETTLED");
        assertThat(diff.billerAmount()).isEqualByComparingTo(new BigDecimal("420.00"));

        // Reconciliation only reads its own copy: the recorded status stays FAILED and no
        // refund or biller result is triggered.
        PaymentRecord after = paymentRecords.findByPaymentRef("PAY-20261208-0099").orElseThrow();
        assertThat(after.status()).isEqualTo(PaymentStatus.FAILED);
    }
}
