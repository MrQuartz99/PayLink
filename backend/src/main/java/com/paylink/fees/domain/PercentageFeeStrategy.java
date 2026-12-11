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
        if (rate.signum() < 0 || rate.compareTo(BigDecimal.ONE) > 0) {
            throw new IllegalArgumentException("Percentage rate must be between 0 and 1");
        }
        FeeValidations.requireNonNegative(minimum, "Minimum fee");
    }

    @Override
    public Money calculate(Money amount) {
        FeeValidations.requireNonNegative(amount, "Bill amount");
        Money calculated = amount.multiply(rate);
        return Money.max(calculated, minimum);
    }
}
