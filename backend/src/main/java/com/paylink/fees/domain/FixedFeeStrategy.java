package com.paylink.fees.domain;

import com.paylink.shared.Money;

/** Flat-fee strategy returning the same configured {@link Money} fee for any bill amount. */
public record FixedFeeStrategy(Money fee) implements FeeStrategy {

    public FixedFeeStrategy {
        FeeValidations.requireNonNegative(fee, "Fixed fee");
    }

    @Override
    public Money calculate(Money amount) {
        FeeValidations.requireNonNegative(amount, "Bill amount");
        return fee;
    }
}
