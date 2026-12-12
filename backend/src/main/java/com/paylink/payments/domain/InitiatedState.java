package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Initial state of a newly created payment: may hold funds or be rejected. */
public final class InitiatedState implements PaymentState {

    @Override
    public PaymentStatus status() {
        return PaymentStatus.INITIATED;
    }

    @Override
    public void onFundsHeld(Payment payment, UUID holdId, Instant at) {
        Objects.requireNonNull(holdId, "holdId must not be null");
        payment.applyFundsHeld(holdId, at);
    }

    @Override
    public void onRejected(Payment payment, String reason, Instant at) {
        payment.applyRejection(reason, at);
    }
}
