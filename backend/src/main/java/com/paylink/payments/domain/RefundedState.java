package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;

/** Skeleton state class for TDD red commit. */
public final class RefundedState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.REFUNDED;
    }
}
