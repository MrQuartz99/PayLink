package com.paylink.payments.web;

import com.paylink.payments.PaymentStatus;
import com.paylink.payments.application.PaymentReadService.PaymentSummaryInfo;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Summary DTO for {@code GET /api/v1/payments} and {@code GET /api/v1/payments/{ref}}. */
public record PaymentSummaryDto(
        UUID id,
        String reference,
        String billerCode,
        String billerName,
        String serviceName,
        UUID customerId,
        String customerName,
        Money billAmount,
        Money fee,
        Money total,
        PaymentStatus status,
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
                info.billAmount(),
                info.fee(),
                info.total(),
                info.status(),
                info.createdAt(),
                info.updatedAt());
    }
}
