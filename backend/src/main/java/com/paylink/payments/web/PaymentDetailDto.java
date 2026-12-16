package com.paylink.payments.web;

import com.paylink.payments.application.PaymentReadService.PaymentDetailInfo;
import java.util.List;

/** Detail response envelope for customer and support payment views. */
public record PaymentDetailDto(
        PaymentSummaryDto payment, List<PaymentEventDto> events, RefundRequestDto refundRequest) {

    public static PaymentDetailDto from(PaymentDetailInfo info) {
        return new PaymentDetailDto(
                PaymentSummaryDto.from(info.payment()),
                info.events().stream().map(PaymentEventDto::from).toList(),
                RefundRequestDto.from(info.refundRequest()));
    }
}
