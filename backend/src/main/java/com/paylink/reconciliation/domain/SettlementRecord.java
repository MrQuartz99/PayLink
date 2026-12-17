package com.paylink.reconciliation.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** Parsed row from a biller's nightly settlement CSV file. */
public record SettlementRecord(
        String paymentRef,
        String billerReference,
        BigDecimal amount,
        String currency,
        SettlementStatus status,
        Instant settledAt) {

    public SettlementRecord {
        Objects.requireNonNull(paymentRef, "paymentRef must not be null");
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(currency, "currency must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(settledAt, "settledAt must not be null");
    }
}
