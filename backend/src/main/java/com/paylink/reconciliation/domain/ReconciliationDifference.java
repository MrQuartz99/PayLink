package com.paylink.reconciliation.domain;

import com.paylink.reconciliation.DifferenceType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Domain representation of a single discrepancy in a reconciliation report. */
public record ReconciliationDifference(
        UUID id,
        String paymentRef,
        String billerReference,
        DifferenceType differenceType,
        String paylinkStatus,
        String billerStatus,
        BigDecimal paylinkAmount,
        BigDecimal billerAmount,
        String currency,
        String details,
        Instant createdAt) {

    public ReconciliationDifference {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(paymentRef, "paymentRef must not be null");
        Objects.requireNonNull(differenceType, "differenceType must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
    }
}
