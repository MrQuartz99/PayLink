package com.paylink.payments;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Public API projection of a payment record for reconciliation and read queries. */
public record PaymentView(
        UUID id,
        String reference,
        UUID customerId,
        UUID agentId,
        UUID serviceId,
        String billerCode,
        Money billAmount,
        Money fee,
        Money total,
        PaymentStatus status,
        Instant createdAt,
        Instant updatedAt) {}
