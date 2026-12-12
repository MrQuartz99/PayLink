package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import java.time.Instant;

/**
 * Biller did not answer within timeout; funds remain held until confirmed or refused via retry,
 * callback, or reconciliation. Never transitions directly to REFUNDED.
 */
public final class UnknownState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.UNKNOWN;
    }

    @Override
    public void onConfirmed(Payment payment, String billerReference, Instant at) {
        payment.applyConfirmation(billerReference, at);
    }

    @Override
    public void onFailed(Payment payment, String reason, Instant at) {
        payment.applyFailure(reason, at);
    }
}
