package com.paylink.fees.domain;

import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Percentage-based fee strategy applying {@code rate} to the bill amount (rounded {@code HALF_UP}
 * to 2 decimals via {@link Money}) and enforcing a {@code minimum} floor.
 */
public record PercentageFeeStrategy(BigDecimal rate, Money minimum) implements FeeStrategy {

    public PercentageFeeStrategy {
        Objects.requireNonNull(rate, "rate must not be null");
        Objects.requireNonNull(minimum, "minimum must not be null");
        if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Percentage rate must be between 0 and 1");
        }
        if (minimum.isNegative()) {
            throw new IllegalArgumentException("Minimum fee must not be negative");
        }
    }

    @Override
    public Money calculate(Money amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        if (amount.isNegative()) {
            throw new IllegalArgumentException("Bill amount must not be negative");
        }
        Money calculated = amount.multiply(rate);
        return Money.max(calculated, minimum);
    }
}
