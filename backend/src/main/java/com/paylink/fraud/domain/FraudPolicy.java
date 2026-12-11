package com.paylink.fraud.domain;

import com.paylink.shared.Money;
import java.util.Objects;

/**
 * Plain-Java domain value object holding configured fraud limits and building the ordered {@link
 * FraudRule} evaluation chain.
 */
public record FraudPolicy(
        Money singlePaymentMin,
        Money singlePaymentMax,
        Money dailyLimitBasic,
        Money dailyLimitVerified,
        int velocityWindowSeconds,
        int velocityMaxPayments,
        int velocityBlockMinutes) {

    public FraudPolicy {
        Objects.requireNonNull(singlePaymentMin, "singlePaymentMin must not be null");
        Objects.requireNonNull(singlePaymentMax, "singlePaymentMax must not be null");
        Objects.requireNonNull(dailyLimitBasic, "dailyLimitBasic must not be null");
        Objects.requireNonNull(dailyLimitVerified, "dailyLimitVerified must not be null");
        if (!singlePaymentMin.isGreaterThan(Money.zero())) {
            throw new IllegalArgumentException("singlePaymentMin must be positive");
        }
        if (singlePaymentMax.isLessThan(singlePaymentMin)) {
            throw new IllegalArgumentException("singlePaymentMax must be >= singlePaymentMin");
        }
        if (!dailyLimitBasic.isGreaterThan(Money.zero())) {
            throw new IllegalArgumentException("dailyLimitBasic must be positive");
        }
        if (dailyLimitVerified.isLessThan(dailyLimitBasic)) {
            throw new IllegalArgumentException("dailyLimitVerified must be >= dailyLimitBasic");
        }
        if (velocityWindowSeconds < 1) {
            throw new IllegalArgumentException("velocityWindowSeconds must be positive");
        }
        if (velocityMaxPayments < 1) {
            throw new IllegalArgumentException("velocityMaxPayments must be at least 1");
        }
        if (velocityBlockMinutes < 1) {
            throw new IllegalArgumentException("velocityBlockMinutes must be positive");
        }
    }

    /**
     * Builds the fraud rule chain: BlockedAccount -> SinglePaymentLimit -> DailyLimit -> Velocity.
     */
    public FraudRule buildRuleChain() {
        FraudRule head = new BlockedAccountRule();
        head.linkWith(new SinglePaymentLimitRule(singlePaymentMin, singlePaymentMax))
                .linkWith(new DailyLimitRule(dailyLimitBasic, dailyLimitVerified))
                .linkWith(new VelocityRule(velocityMaxPayments));
        return head;
    }
}
