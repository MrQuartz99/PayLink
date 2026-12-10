package com.paylink.accounts.domain;

import com.paylink.shared.Money;
import java.time.Instant;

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
        throw new UnsupportedOperationException("not implemented yet");
    }
}
