package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;

/** Terminal state: rejected before funds were held (fraud rule or insufficient funds). */
public final class RejectedState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.REJECTED;
    }

    @Override
    public boolean isFinal() {
        return true;
    }
}
