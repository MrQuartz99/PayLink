package com.paylink.fraud.domain;

import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudResult;
import java.time.Duration;
import java.util.Objects;

/**
 * Rejects payment attempts once the configured maximum count in the velocity window is reached and
 * asks the caller to block the customer for {@code blockFor} (FR-19).
 */
public class VelocityRule extends FraudRule {

    private final int maxPayments;
    private final Duration blockFor;

    public VelocityRule(int maxPayments, Duration blockFor) {
        if (maxPayments < 1) {
            throw new IllegalArgumentException("Velocity max payments must be at least 1");
        }
        this.blockFor = Objects.requireNonNull(blockFor, "blockFor must not be null");
        if (blockFor.isNegative() || blockFor.isZero()) {
            throw new IllegalArgumentException("Velocity block duration must be positive");
        }
        this.maxPayments = maxPayments;
    }

    @Override
    protected FraudResult evaluate(FraudCheckRequest request) {
        if (request.paymentsLastMinute() < 0) {
            throw new IllegalArgumentException("paymentsLastMinute must not be negative");
        }
        if (request.paymentsLastMinute() >= maxPayments) {
            return FraudResult.rejectAndBlock(
                    "VELOCITY_LIMIT_EXCEEDED",
                    "velocity limit exceeded; account blocked for "
                            + blockFor.toMinutes()
                            + " minutes",
                    blockFor);
        }
        return FraudResult.allow();
    }
}
