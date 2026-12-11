package com.paylink.fees.domain;

import com.paylink.shared.Money;
import java.util.Objects;

/**
 * Single fee bracket in a {@link TieredFeeStrategy}. A {@code null} {@code upTo} boundary denotes
 * the unbounded top bracket; bounded tiers match amounts up to and including {@code upTo}.
 */
public record FeeTier(Money upTo, Money fee) {

    public FeeTier {
        Objects.requireNonNull(fee, "fee must not be null");
        if (fee.isNegative()) {
            throw new IllegalArgumentException("Tier fee must not be negative");
        }
        if (upTo != null && !upTo.isGreaterThan(Money.zero())) {
            throw new IllegalArgumentException("Tier upper bound must be positive");
        }
    }

    public boolean matches(Money amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        return upTo == null || !amount.isGreaterThan(upTo);
    }
}
