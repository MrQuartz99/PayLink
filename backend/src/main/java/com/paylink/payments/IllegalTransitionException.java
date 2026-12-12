package com.paylink.payments;

import com.paylink.shared.BusinessRuleException;

/**
 * Thrown when a payment attempts a state transition not permitted by Brief section 2.5 (HTTP 422).
 */
public class IllegalTransitionException extends BusinessRuleException {

    private final PaymentStatus fromStatus;
    private final PaymentStatus attemptedStatus;

    public IllegalTransitionException(PaymentStatus fromStatus, PaymentStatus attemptedStatus) {
        super(
                "ILLEGAL_PAYMENT_TRANSITION",
                "Illegal payment state transition from " + fromStatus + " to " + attemptedStatus);
        this.fromStatus = fromStatus;
        this.attemptedStatus = attemptedStatus;
    }

    public PaymentStatus fromStatus() {
        return fromStatus;
    }

    public PaymentStatus attemptedStatus() {
        return attemptedStatus;
    }
}
