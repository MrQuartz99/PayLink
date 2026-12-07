package com.paylink.accounts;

import com.paylink.shared.Money;
import java.util.UUID;

/** Public API for wallet balances, holds, captures, releases, and ledger credits. */
public interface WalletService {

    WalletBalance balanceOf(UUID walletId);

    UUID walletIdOf(UUID ownerId);

    UUID hold(UUID walletId, Money amount, String paymentRef);

    void capture(UUID holdId);

    void release(UUID holdId);

    void credit(UUID walletId, Money amount, LedgerEntryType type, String reference);
}
