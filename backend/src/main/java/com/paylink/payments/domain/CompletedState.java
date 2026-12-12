package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;

/** Terminal state: biller confirmed payment and held funds were captured. */
public final class CompletedState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.COMPLETED;
    }

    @Override
    public boolean isFinal() {
        return true;
    }
}
