package com.paylink.payments.web;

import com.paylink.payments.domain.BillInquiry;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.UUID;

/** Response payload for {@code POST /api/v1/payments/inquiries} (FR-8). */
public record BillInquiryResponseDto(
        UUID inquiryId,
        UUID serviceId,
        String billerCode,
        String customerName,
        Money billAmount,
        Money fee,
        Money total,
        Instant expiresAt) {

    public static BillInquiryResponseDto from(BillInquiry inquiry) {
        return new BillInquiryResponseDto(
                inquiry.id(),
                inquiry.serviceId(),
                inquiry.billerCode(),
                inquiry.customerName(),
                inquiry.billAmount(),
                inquiry.fee(),
                inquiry.total(),
                inquiry.expiresAt());
    }
}
