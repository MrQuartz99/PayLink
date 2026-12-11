package com.paylink.fees.domain;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.Objects;

/**
 * Decorator {@link FeeStrategy} that waives the fee ({@code 0.00 EGP}) while {@code promotion} is
 * active at {@code at}, and delegates to {@code base} otherwise.
 */
public record PromotionFeeStrategy(Promotion promotion, FeeStrategy base, Instant at)
        implements FeeStrategy {

    public PromotionFeeStrategy {
        Objects.requireNonNull(promotion, "promotion must not be null");
        Objects.requireNonNull(base, "base must not be null");
        Objects.requireNonNull(at, "at must not be null");
    }

    @Override
    public Money calculate(Money amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        return promotion.isActive(at) ? Money.zero() : base.calculate(amount);
    }
}
