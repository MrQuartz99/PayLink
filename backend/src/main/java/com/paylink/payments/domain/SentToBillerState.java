package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;

/** Skeleton state class for TDD red commit. */
public final class SentToBillerState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.SENT_TO_BILLER;
    }
}
