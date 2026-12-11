package com.paylink.fees.domain;

import com.paylink.shared.Money;

/**
 * Domain strategy contract (plain Java, no framework annotations) for calculating the service fee
 * of a bill payment.
 */
@FunctionalInterface
public interface FeeStrategy {

    Money calculate(Money amount);
}
