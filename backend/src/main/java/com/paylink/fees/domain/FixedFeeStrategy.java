package com.paylink.fees.domain;

import com.paylink.shared.Money;
import java.util.Objects;

/** Flat-fee strategy returning the same configured {@link Money} fee for any bill amount. */
public record FixedFeeStrategy(Money fee) implements FeeStrategy {

    public FixedFeeStrategy {
        Objects.requireNonNull(fee, "fee must not be null");
        if (fee.isNegative()) {
            throw new IllegalArgumentException("Fixed fee must not be negative");
        }
    }

    @Override
    public Money calculate(Money amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        if (amount.isNegative()) {
            throw new IllegalArgumentException("Bill amount must not be negative");
        }
        return fee;
    }
}
