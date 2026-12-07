package com.paylink.payments;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Domain event published when a payment transitions to {@link PaymentStatus#COMPLETED}. */
public record PaymentCompleted(
        String reference,
        UUID paymentId,
        UUID customerId,
        UUID agentId,
        String billerCode,
        Money billAmount,
        Money fee,
        Money total,
        Instant occurredAt) {}
