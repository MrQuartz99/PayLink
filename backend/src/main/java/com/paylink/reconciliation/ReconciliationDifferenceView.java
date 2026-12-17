package com.paylink.reconciliation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Public API projection of a single discrepancy recorded in a reconciliation report (FR-26). */
public record ReconciliationDifferenceView(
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
        Instant createdAt) {}
