package com.paylink.fees.domain;

import com.paylink.shared.Money;

/**
 * Single fee bracket in a {@link TieredFeeStrategy}. A {@code null} {@code upTo} boundary denotes
 * the unbounded top bracket; bounded tiers match amounts up to and including {@code upTo}.
 */
public record FeeTier(Money upTo, Money fee) {

    public FeeTier {
        FeeValidations.requireNonNegative(fee, "Tier fee");
        if (upTo != null && !upTo.isGreaterThan(Money.zero())) {
            throw new IllegalArgumentException("Tier upper bound must be positive");
        }
    }

    public boolean matches(Money amount) {
        FeeValidations.requireNonNegative(amount, "Bill amount");
        return upTo == null || !amount.isGreaterThan(upTo);
    }
}
