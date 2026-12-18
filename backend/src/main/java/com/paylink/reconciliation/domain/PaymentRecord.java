package com.paylink.reconciliation.domain;

import com.paylink.payments.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/**
 * Reconciliation's own view of one PayLink payment, built from payment events. {@code amount} is
 * the bill amount (the figure the biller settles), not the total including fee.
 */
public record PaymentRecord(
        String paymentRef,
        String billerCode,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        Instant createdAt,
        Instant occurredAt,
        Instant updatedAt) {

    public PaymentRecord {
        Objects.requireNonNull(paymentRef, "paymentRef must not be null");
        Objects.requireNonNull(billerCode, "billerCode must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }
}
