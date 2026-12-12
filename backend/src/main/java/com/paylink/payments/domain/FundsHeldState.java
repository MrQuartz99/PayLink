package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import java.time.Instant;

/** Funds have been reserved in the payer's wallet; next step is sending to the biller. */
public final class FundsHeldState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.FUNDS_HELD;
    }

    @Override
    public void onSentToBiller(Payment payment, Instant at) {
        payment.applySentToBiller(at);
    }
}
