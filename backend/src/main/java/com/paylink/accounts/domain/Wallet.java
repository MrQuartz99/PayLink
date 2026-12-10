package com.paylink.accounts.domain;

import com.paylink.shared.Money;
import java.util.List;
import java.util.UUID;

/**
 * A wallet's balances, derived from its ledger lines (never stored). This is an immutable snapshot:
 * {@link #placeHold} validates against the current available balance and returns the line to
 * append; the caller rebuilds the snapshot from the ledger after appending.
 */
public final class Wallet {

    private final UUID walletId;
    private final Money available;
    private final Money held;

    private Wallet(UUID walletId, Money available, Money held) {
        this.walletId = walletId;
        this.available = available;
        this.held = held;
    }

    /** Builds a snapshot by summing the available/held deltas of every ledger line. */
    public static Wallet fromLedger(UUID walletId, List<LedgerLine> lines) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    /** Builds a snapshot from SQL SUM() results (used by the application service). */
    public static Wallet ofBalances(UUID walletId, Money available, Money held) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public UUID walletId() {
        return walletId;
    }

    public Money available() {
        return available;
    }

    public Money held() {
        return held;
    }

    /**
     * Validates a hold of {@code amount}: throws {@code InsufficientFundsException} when the amount
     * is above the available balance, {@code IllegalArgumentException} when it is not positive.
     * Returns the HOLD ledger line on success; this wallet is not mutated.
     */
    public LedgerLine placeHold(Money amount, String reference) {
        throw new UnsupportedOperationException("not implemented yet");
    }
}
