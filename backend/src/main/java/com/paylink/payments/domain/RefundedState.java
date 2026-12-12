package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;

/** Terminal state: held funds from a FAILED payment have been released back to the wallet. */
public final class RefundedState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.REFUNDED;
    }

    @Override
    public boolean isFinal() {
        return true;
    }
}
