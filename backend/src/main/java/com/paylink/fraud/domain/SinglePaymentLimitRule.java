package com.paylink.fraud.domain;

import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudResult;
import com.paylink.shared.Money;
import java.util.Objects;

/** Enforces inclusive single-payment lower and upper bounds (FR-18). */
public class SinglePaymentLimitRule extends FraudRule {

    private final Money minAmount;
    private final Money maxAmount;

    public SinglePaymentLimitRule(Money minAmount, Money maxAmount) {
        this.minAmount = Objects.requireNonNull(minAmount, "minAmount must not be null");
        this.maxAmount = Objects.requireNonNull(maxAmount, "maxAmount must not be null");
        if (!minAmount.isGreaterThan(Money.zero())) {
            throw new IllegalArgumentException("Minimum single payment amount must be positive");
        }
        if (maxAmount.isLessThan(minAmount)) {
            throw new IllegalArgumentException("Maximum single payment amount must be >= minimum");
        }
    }

    @Override
    protected FraudResult evaluate(FraudCheckRequest request) {
        Money amount = Objects.requireNonNull(request.amount(), "amount must not be null");
        if (amount.isLessThan(minAmount) || amount.isGreaterThan(maxAmount)) {
            return FraudResult.reject(
                    "SINGLE_PAYMENT_LIMIT_EXCEEDED",
                    "Amount outside single-payment limits (" + minAmount + " - " + maxAmount + ")");
        }
        return FraudResult.allow();
    }
}
