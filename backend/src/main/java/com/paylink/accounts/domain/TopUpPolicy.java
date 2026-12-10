package com.paylink.accounts.domain;

import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.Objects;

/**
 * Top-up rules (FR-4, plan E8): plain Java, no Spring. The caller passes the configured limits and
 * the current time in, so the policy itself contains no business literals and never reads the
 * clock.
 */
public final class TopUpPolicy {

    /**
     * Rejects a top-up when the customer is blocked at {@code now} ({@code ACCOUNT_BLOCKED}) or the
     * amount is outside [{@code minAmount}, {@code maxAmount}] inclusive ({@code
     * TOP_UP_OUT_OF_RANGE}; zero and negative amounts are out of range).
     */
    public void validate(
            Money amount, Money minAmount, Money maxAmount, Instant blockedUntil, Instant now) {
        Objects.requireNonNull(amount, "amount must not be null");
        Objects.requireNonNull(minAmount, "minAmount must not be null");
        Objects.requireNonNull(maxAmount, "maxAmount must not be null");
        Objects.requireNonNull(now, "now must not be null");
        checkNotBlocked(blockedUntil, now);
        checkWithinRange(amount, minAmount, maxAmount);
    }

    private void checkNotBlocked(Instant blockedUntil, Instant now) {
        if (blockedUntil != null && blockedUntil.isAfter(now)) {
            throw new BusinessRuleException(
                    "ACCOUNT_BLOCKED", "Account is blocked until " + blockedUntil);
        }
    }

    private void checkWithinRange(Money amount, Money minAmount, Money maxAmount) {
        if (amount.isLessThan(minAmount) || amount.isGreaterThan(maxAmount)) {
            throw new BusinessRuleException(
                    "TOP_UP_OUT_OF_RANGE",
                    "Top-up amount " + amount + " is outside " + minAmount + " to " + maxAmount);
        }
    }
}
