package com.paylink.fees.domain;

import com.paylink.shared.Money;
import java.util.Objects;

/** Package-private domain preconditions for monetary fee rules and bill amounts. */
final class FeeValidations {

    private FeeValidations() {}

    static Money requireNonNegative(Money value, String label) {
        Objects.requireNonNull(value, label + " must not be null");
        if (value.isNegative()) {
            throw new IllegalArgumentException(label + " must not be negative");
        }
        return value;
    }
}
