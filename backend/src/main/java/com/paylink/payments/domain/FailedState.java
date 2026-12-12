package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import java.time.Instant;

/**
 * Non-terminal state: biller refused or reconciliation confirmed no payment. Must release the
 * wallet hold and transition to REFUNDED.
 */
public final class FailedState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.FAILED;
    }

    @Override
    public void onRefunded(Payment payment, String reason, Instant at) {
        payment.applyRefund(reason, at);
    }
}
