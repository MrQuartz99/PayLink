package com.paylink.payments.web;

import com.paylink.payments.PaymentResult;
import com.paylink.payments.PaymentStatus;
import com.paylink.shared.Money;

/** Response payload for {@code POST /api/v1/payments} (FR-9, FR-10). */
public record PaymentResultDto(String reference, PaymentStatus status, Money total, String reason) {

    public static PaymentResultDto from(PaymentResult result) {
        return new PaymentResultDto(
                result.reference(), result.status(), result.total(), result.reason());
    }
}
