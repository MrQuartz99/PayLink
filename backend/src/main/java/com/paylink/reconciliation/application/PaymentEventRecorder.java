package com.paylink.reconciliation.application;

import com.paylink.payments.PaymentCompleted;
import com.paylink.payments.PaymentFailed;
import com.paylink.payments.PaymentRefunded;
import com.paylink.payments.PaymentSentToBiller;
import com.paylink.payments.PaymentStatus;
import com.paylink.payments.PaymentUnknown;
import com.paylink.reconciliation.domain.PaymentRecord;
import com.paylink.reconciliation.domain.PaymentRecordRepository;
import com.paylink.shared.Money;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Keeps reconciliation's {@code payment_record} read model up to date from payment events. Plain
 * synchronous {@code @EventListener}s, so each upsert runs in the publisher's transaction and the
 * row is committed exactly when the payment change is.
 */
@Component
public class PaymentEventRecorder {

    private final PaymentRecordRepository repository;
    private final Clock clock;

    public PaymentEventRecorder(PaymentRecordRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @EventListener
    public void onPaymentSentToBiller(PaymentSentToBiller event) {
        upsert(
                event.reference(),
                event.billerCode(),
                event.billAmount(),
                PaymentStatus.SENT_TO_BILLER,
                event.occurredAt());
    }

    @EventListener
    public void onPaymentUnknown(PaymentUnknown event) {
        upsert(
                event.reference(),
                event.billerCode(),
                event.billAmount(),
                PaymentStatus.UNKNOWN,
                event.occurredAt());
    }

    @EventListener
    public void onPaymentCompleted(PaymentCompleted event) {
        upsert(
                event.reference(),
                event.billerCode(),
                event.billAmount(),
                PaymentStatus.COMPLETED,
                event.occurredAt());
    }

    @EventListener
    public void onPaymentFailed(PaymentFailed event) {
        upsert(
                event.reference(),
                event.billerCode(),
                event.billAmount(),
                PaymentStatus.FAILED,
                event.occurredAt());
    }

    @EventListener
    public void onPaymentRefunded(PaymentRefunded event) {
        upsert(
                event.reference(),
                event.billerCode(),
                event.billAmount(),
                PaymentStatus.REFUNDED,
                event.occurredAt());
    }

    private void upsert(
            String reference,
            String billerCode,
            Money billAmount,
            PaymentStatus status,
            Instant occurredAt) {
        Instant now = clock.instant();
        Optional<PaymentRecord> existing = repository.findByPaymentRef(reference);
        // createdAt is the first event seen for the payment; later events only move status.
        Instant createdAt = existing.map(PaymentRecord::createdAt).orElse(occurredAt);
        repository.save(
                new PaymentRecord(
                        reference,
                        billerCode.trim().toUpperCase(Locale.ROOT),
                        billAmount.amount(),
                        billAmount.currency(),
                        status,
                        createdAt,
                        occurredAt,
                        now));
    }
}
