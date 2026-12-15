package com.paylink.payments.domain;

import com.paylink.integration.BillPaymentResponse;

/**
 * Command pattern interface encapsulating a biller status-query operation that can be scheduled,
 * persisted as a {@link RetryTask}, and executed asynchronously by the retry worker (FR-13).
 */
@FunctionalInterface
public interface PaymentCommand {

    BillPaymentResponse execute();
}
