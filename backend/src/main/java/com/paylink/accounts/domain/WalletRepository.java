package com.paylink.accounts.domain;

import com.paylink.shared.Money;
import java.util.Optional;
import java.util.UUID;

/**
 * Domain outbound port (plain Java interface, copied from the catalog slice): persistence lookups
 * the wallet application service needs, without leaking JPA types into domain logic. Money methods
 * always take the wallet row lock first (plan D3/D4).
 */
public interface WalletRepository {

    /** {@code SELECT ... FOR UPDATE} on the wallet row; false when the wallet does not exist. */
    boolean lockWallet(UUID walletId);

    boolean walletExists(UUID walletId);

    Optional<UUID> walletIdOfOwner(UUID ownerId);

    /** True when the wallet already has a ledger entry with this reference. */
    boolean hasEntry(UUID walletId, String reference);

    /** Available/held balances as SQL SUM()s over the ledger (never a stored column). */
    Wallet balances(UUID walletId);

    Optional<HoldRecord> findHold(UUID holdId);

    /** Inserts the ACTIVE hold row and returns its id. */
    UUID saveHold(UUID walletId, Money amount, String reference);

    void markHold(UUID holdId, HoldStatus status);

    /**
     * Appends one immutable ledger entry and returns its id. {@code holdId} is null for credits.
     */
    UUID append(UUID walletId, LedgerLine line, UUID holdId);

    /**
     * Opens a wallet for an owner (existing id when the owner already has one is handled by the
     * caller).
     */
    UUID openWallet(UUID ownerId, WalletOwnerType type);
}
