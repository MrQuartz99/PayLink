package com.paylink.payments.web;

import com.paylink.payments.PaymentStatus;
import com.paylink.payments.application.PaymentReadService.PaymentSummaryInfo;
import com.paylink.payments.domain.RefundStatus;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Summary DTO for customer and support payment lists/details. */
public record PaymentSummaryDto(
        UUID id,
        String reference,
        String billerCode,
        String billerName,
        String serviceName,
        UUID customerId,
        String customerName,
        UUID agentId,
        Money billAmount,
        Money fee,
        Money total,
        Money agentCommission,
        PaymentStatus status,
        RefundStatus refundStatus,
        String failureReason,
        Instant createdAt,
        Instant updatedAt) {

    public static PaymentSummaryDto from(PaymentSummaryInfo info) {
        return new PaymentSummaryDto(
                info.id(),
                info.reference(),
                info.billerCode(),
                info.billerName(),
                info.serviceName(),
                info.customerId(),
                info.customerName(),
                info.agentId(),
                info.billAmount(),
                info.fee(),
                info.total(),
                info.agentCommission(),
                info.status(),
                info.refundStatus(),
                info.failureReason(),
                info.createdAt(),
                info.updatedAt());
    }
}
