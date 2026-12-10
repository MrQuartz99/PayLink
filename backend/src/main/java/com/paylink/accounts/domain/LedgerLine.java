package com.paylink.accounts.domain;

import com.paylink.accounts.LedgerEntryType;
import com.paylink.shared.Money;
import java.util.Objects;

/** One ledger line's effect on a wallet (plan D1/D2): two signed deltas. */
public record LedgerLine(
        LedgerEntryType type, Money availableDelta, Money heldDelta, String reference) {

    public LedgerLine {
        Objects.requireNonNull(type, "type must not be null");
        Objects.requireNonNull(availableDelta, "availableDelta must not be null");
        Objects.requireNonNull(heldDelta, "heldDelta must not be null");
        Objects.requireNonNull(reference, "reference must not be null");
    }

    /** Credits only: TOP_UP, FEE_INCOME, COMMISSION, REFUND. Effect: (+a, 0). */
    public static LedgerLine credit(LedgerEntryType type, Money amount, String reference) {
        if (!isCreditType(type)) {
            throw new IllegalArgumentException("Not a credit type: " + type);
        }
        requirePositive(amount);
        return new LedgerLine(type, amount, Money.zero(), reference);
    }

    /** Reserves money: effect (-a, +a). */
    public static LedgerLine hold(Money amount, String reference) {
        requirePositive(amount);
        return new LedgerLine(LedgerEntryType.HOLD, negated(amount), amount, reference);
    }

    /** Spends held money for good: effect (0, -a). */
    public static LedgerLine capture(Money amount, String reference) {
        requirePositive(amount);
        return new LedgerLine(LedgerEntryType.CAPTURE, Money.zero(), negated(amount), reference);
    }

    /** Gives held money back: effect (+a, -a). */
    public static LedgerLine release(Money amount, String reference) {
        requirePositive(amount);
        return new LedgerLine(LedgerEntryType.HOLD_RELEASE, amount, negated(amount), reference);
    }

    /** The four types a plain credit may use; holds/captures/releases use their own factories. */
    private static boolean isCreditType(LedgerEntryType type) {
        return type == LedgerEntryType.TOP_UP
                || type == LedgerEntryType.FEE_INCOME
                || type == LedgerEntryType.COMMISSION
                || type == LedgerEntryType.REFUND;
    }

    /** Negative of a positive amount (callers validate with requirePositive first). */
    private static Money negated(Money amount) {
        return Money.zero().subtract(amount);
    }

    private static void requirePositive(Money amount) {
        Objects.requireNonNull(amount, "amount must not be null");
        if (amount.isZero() || amount.isNegative()) {
            throw new IllegalArgumentException("amount must be positive: " + amount);
        }
    }
}
