package com.paylink.payments;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/**
 * Domain event published when funds are held and a payment is sent to its biller ({@link
 * PaymentStatus#SENT_TO_BILLER}). Lets reconciliation expect the payment in the settlement file
 * even if no final answer arrives.
 */
public record PaymentSentToBiller(
        String reference,
        UUID paymentId,
        UUID customerId,
        UUID agentId,
        String billerCode,
        Money billAmount,
        Money fee,
        Money total,
        Instant occurredAt) {}
