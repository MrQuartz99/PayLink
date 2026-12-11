package com.paylink.fraud.domain;

import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudResult;

/** Rejects payment attempts once the configured maximum velocity count in the window is reached. */
public class VelocityRule extends FraudRule {

    private final int maxPayments;

    public VelocityRule(int maxPayments) {
        if (maxPayments < 1) {
            throw new IllegalArgumentException("Velocity max payments must be at least 1");
        }
        this.maxPayments = maxPayments;
    }

    @Override
    protected FraudResult evaluate(FraudCheckRequest request) {
        if (request.paymentsLastMinute() < 0) {
            throw new IllegalArgumentException("paymentsLastMinute must not be negative");
        }
        if (request.paymentsLastMinute() >= maxPayments) {
            return FraudResult.reject(
                    "VELOCITY_LIMIT_EXCEEDED",
                    "Velocity limit exceeded; account temporarily blocked");
        }
        return FraudResult.allow();
    }
}
