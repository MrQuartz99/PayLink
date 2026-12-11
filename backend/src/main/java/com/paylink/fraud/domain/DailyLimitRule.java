package com.paylink.fraud.domain;

import com.paylink.accounts.VerificationLevel;
import com.paylink.fraud.FraudCheckRequest;
import com.paylink.fraud.FraudResult;
import com.paylink.shared.Money;
import java.util.Objects;

/** Enforces cumulative daily spending limits per {@link VerificationLevel} tier (FR-18). */
public class DailyLimitRule extends FraudRule {

    private final Money basicLimit;
    private final Money verifiedLimit;

    public DailyLimitRule(Money basicLimit, Money verifiedLimit) {
        this.basicLimit = Objects.requireNonNull(basicLimit, "basicLimit must not be null");
        this.verifiedLimit =
                Objects.requireNonNull(verifiedLimit, "verifiedLimit must not be null");
        if (!basicLimit.isGreaterThan(Money.zero())) {
            throw new IllegalArgumentException("Basic daily limit must be positive");
        }
        if (verifiedLimit.isLessThan(basicLimit)) {
            throw new IllegalArgumentException("Verified daily limit must be >= basic daily limit");
        }
    }

    @Override
    protected FraudResult evaluate(FraudCheckRequest request) {
        Money amount = Objects.requireNonNull(request.amount(), "amount must not be null");
        Money paidToday = Objects.requireNonNull(request.paidToday(), "paidToday must not be null");
        if (amount.isNegative() || paidToday.isNegative()) {
            throw new IllegalArgumentException("amount and paidToday must not be negative");
        }
        VerificationLevel level =
                Objects.requireNonNull(
                        request.verificationLevel(), "verificationLevel must not be null");

        Money limit =
                switch (level) {
                    case BASIC -> basicLimit;
                    case VERIFIED -> verifiedLimit;
                };

        if (paidToday.add(amount).isGreaterThan(limit)) {
            return FraudResult.reject(
                    "DAILY_LIMIT_EXCEEDED", "Daily payment limit of " + limit + " exceeded");
        }
        return FraudResult.allow();
    }
}
