package com.paylink.payments;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Domain event published when a payment hold is released ({@link PaymentStatus#REFUNDED}). */
public record PaymentRefunded(
        String reference,
        UUID paymentId,
        UUID customerId,
        UUID agentId,
        String billerCode,
        Money billAmount,
        Money fee,
        Money total,
        Instant occurredAt) {}
