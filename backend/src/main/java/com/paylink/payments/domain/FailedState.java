package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;

/** Skeleton state class for TDD red commit. */
public final class FailedState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.FAILED;
    }
}
