package com.paylink.payments;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Domain event published when a payment transitions to {@link PaymentStatus#FAILED}. */
public record PaymentFailed(
        String reference,
        UUID paymentId,
        UUID customerId,
        UUID agentId,
        String billerCode,
        Money billAmount,
        Money fee,
        Money total,
        String reason,
        Instant occurredAt) {}
