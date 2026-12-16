package com.paylink.payments.web;

import com.paylink.payments.PaymentStatus;
import com.paylink.payments.application.PaymentReadService.AgentPaymentReceiptInfo;
import com.paylink.shared.Money;
import java.time.Instant;

/** Receipt response for {@code POST /api/v1/agent/payments} (FR-17). */
public record AgentPaymentReceiptDto(
        String reference,
        PaymentStatus status,
        Money billAmount,
        Money fee,
        Money total,
        Money commissionEarned,
        String reason,
        Instant createdAt) {

    public static AgentPaymentReceiptDto from(AgentPaymentReceiptInfo info) {
        return new AgentPaymentReceiptDto(
                info.reference(),
                info.status(),
                info.billAmount(),
                info.fee(),
                info.total(),
                info.commissionEarned(),
                info.reason(),
                info.createdAt());
    }
}
