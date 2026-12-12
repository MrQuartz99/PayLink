package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import java.time.Instant;

/** Request has been sent to the biller; may confirm, fail, or time out to UNKNOWN. */
public final class SentToBillerState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.SENT_TO_BILLER;
    }

    @Override
    public void onConfirmed(Payment payment, String billerReference, Instant at) {
        payment.applyConfirmation(billerReference, at);
    }

    @Override
    public void onFailed(Payment payment, String reason, Instant at) {
        payment.applyFailure(reason, at);
    }

    @Override
    public void onTimeout(Payment payment, String reason, Instant at) {
        payment.applyUnknown(reason, at);
    }
}
