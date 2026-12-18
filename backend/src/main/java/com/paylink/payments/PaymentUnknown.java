package com.paylink.payments;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * Domain event published when a biller gives no answer and a payment becomes {@link
 * PaymentStatus#UNKNOWN}. Funds stay held; nightly reconciliation settles the outcome.
 */
public record PaymentUnknown(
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
