package com.paylink.accounts.domain;

import com.paylink.accounts.LedgerEntryType;
import com.paylink.shared.Money;

/** One ledger line's effect on a wallet (plan D1/D2): two signed deltas. */
public record LedgerLine(
        LedgerEntryType type, Money availableDelta, Money heldDelta, String reference) {

    /** Credits only: TOP_UP, FEE_INCOME, COMMISSION, REFUND. Effect: (+a, 0). */
    public static LedgerLine credit(LedgerEntryType type, Money amount, String reference) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    /** Reserves money: effect (-a, +a). */
    public static LedgerLine hold(Money amount, String reference) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    /** Spends held money for good: effect (0, -a). */
    public static LedgerLine capture(Money amount, String reference) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    /** Gives held money back: effect (+a, -a). */
    public static LedgerLine release(Money amount, String reference) {
        throw new UnsupportedOperationException("not implemented yet");
    }
}
