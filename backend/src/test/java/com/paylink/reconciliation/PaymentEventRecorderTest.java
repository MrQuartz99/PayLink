package com.paylink.reconciliation;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.payments.PaymentCompleted;
import com.paylink.payments.PaymentFailed;
import com.paylink.payments.PaymentRefunded;
import com.paylink.payments.PaymentSentToBiller;
import com.paylink.payments.PaymentStatus;
import com.paylink.payments.PaymentUnknown;
import com.paylink.reconciliation.application.PaymentEventRecorder;
import com.paylink.reconciliation.domain.PaymentRecord;
import com.paylink.shared.Money;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PaymentEventRecorderTest {

    private static final Instant COMPLETED_AT = Instant.parse("2026-12-08T10:00:00Z");
    private static final Instant REFUNDED_AT = Instant.parse("2026-12-08T11:00:00Z");
    private static final Instant NOW = Instant.parse("2026-12-08T11:00:05Z");

    private InMemoryPaymentRecordRepository repository;
    private PaymentEventRecorder recorder;

    @BeforeEach
    void setUp() {
        repository = new InMemoryPaymentRecordRepository();
        recorder = new PaymentEventRecorder(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void completedThenRefundedUpsertsOneRowEndingRefunded() {
        UUID paymentId = UUID.randomUUID();
        recorder.onPaymentCompleted(
                completed("PAY-1", paymentId, "electroco", "350.00", COMPLETED_AT));
        recorder.onPaymentRefunded(
                refunded("PAY-1", paymentId, "ELECTROCO", "350.00", REFUNDED_AT));

        PaymentRecord record = repository.findByPaymentRef("PAY-1").orElseThrow();
        assertThat(record.status()).isEqualTo(PaymentStatus.REFUNDED);
        assertThat(record.billerCode()).isEqualTo("ELECTROCO");
        assertThat(record.amount()).isEqualByComparingTo("350.00");
        assertThat(record.currency()).isEqualTo("EGP");
        assertThat(record.createdAt()).isEqualTo(COMPLETED_AT);
        assertThat(record.occurredAt()).isEqualTo(REFUNDED_AT);
        assertThat(record.updatedAt()).isEqualTo(NOW);
        assertThat(repository.findCreatedBetween(COMPLETED_AT, REFUNDED_AT.plusSeconds(1)))
                .hasSize(1);
    }

    @Test
    void sentToBillerThenUnknownKeepsSendTimeAsCreatedAt() {
        UUID paymentId = UUID.randomUUID();
        recorder.onPaymentSentToBiller(
                new PaymentSentToBiller(
                        "PAY-3",
                        paymentId,
                        UUID.randomUUID(),
                        null,
                        "ELECTROCO",
                        Money.of("350.00"),
                        Money.of("2.50"),
                        Money.of("352.50"),
                        COMPLETED_AT));
        recorder.onPaymentUnknown(
                new PaymentUnknown(
                        "PAY-3",
                        paymentId,
                        UUID.randomUUID(),
                        null,
                        "ELECTROCO",
                        Money.of("350.00"),
                        Money.of("2.50"),
                        Money.of("352.50"),
                        "no answer",
                        REFUNDED_AT));

        PaymentRecord record = repository.findByPaymentRef("PAY-3").orElseThrow();
        assertThat(record.status()).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(record.createdAt()).isEqualTo(COMPLETED_AT);
        assertThat(record.occurredAt()).isEqualTo(REFUNDED_AT);
    }

    @Test
    void failedEventRecordsFailedStatus() {
        recorder.onPaymentFailed(
                new PaymentFailed(
                        "PAY-2",
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        null,
                        "AQUACO",
                        Money.of("100.00"),
                        Money.of("2.50"),
                        Money.of("102.50"),
                        "declined",
                        COMPLETED_AT));

        assertThat(repository.findByPaymentRef("PAY-2").orElseThrow().status())
                .isEqualTo(PaymentStatus.FAILED);
    }

    private static PaymentCompleted completed(
            String reference, UUID paymentId, String billerCode, String amount, Instant at) {
        return new PaymentCompleted(
                reference,
                paymentId,
                UUID.randomUUID(),
                null,
                billerCode,
                Money.of(amount),
                Money.of("2.50"),
                Money.of("352.50"),
                at);
    }

    private static PaymentRefunded refunded(
            String reference, UUID paymentId, String billerCode, String amount, Instant at) {
        return new PaymentRefunded(
                reference,
                paymentId,
                UUID.randomUUID(),
                null,
                billerCode,
                Money.of(amount),
                Money.of("2.50"),
                Money.of("352.50"),
                at);
    }
}
