package com.paylink.accounts.application;

import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.WalletBalance;
import com.paylink.accounts.WalletService;
import com.paylink.accounts.domain.HoldRecord;
import com.paylink.accounts.domain.HoldStatus;
import com.paylink.accounts.domain.LedgerLine;
import com.paylink.accounts.domain.Wallet;
import com.paylink.accounts.domain.WalletRepository;
import com.paylink.audit.MoneyMoved;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service implementing the {@link WalletService} public API. Every money movement
 * follows the same lock order (plan D3): lock the {@code wallet} row first ({@code SELECT ... FOR
 * UPDATE}), then read/change the hold and append the ledger entry. One lock order means no
 * deadlocks, and the row lock serialises concurrent holds on one wallet (hard case 4).
 *
 * <p>Every ledger entry publishes exactly one {@link MoneyMoved} event inside the transaction (plan
 * D9), so the audit listener (#32) can write its record in the same transaction.
 */
@Service
public class WalletApplicationService implements WalletService {

    private final WalletRepository walletRepository;
    private final ApplicationEventPublisher publisher;
    private final CurrentActor currentActor;

    public WalletApplicationService(
            WalletRepository walletRepository,
            ApplicationEventPublisher publisher,
            CurrentActor currentActor) {
        this.walletRepository = walletRepository;
        this.publisher = publisher;
        this.currentActor = currentActor;
    }

    /** Money rule: balances are ledger SUM()s read in this transaction; nothing is stored. */
    @Override
    @Transactional(readOnly = true)
    public WalletBalance balanceOf(UUID walletId) {
        if (!walletRepository.walletExists(walletId)) {
            throw new NotFoundException("WALLET_NOT_FOUND", "Wallet not found: " + walletId);
        }
        Wallet wallet = walletRepository.balances(walletId);
        return new WalletBalance(wallet.walletId(), wallet.available(), wallet.held());
    }

    /** Money rule: one wallet per owner, found by the unique {@code wallet.owner_id}. */
    @Override
    @Transactional(readOnly = true)
    public UUID walletIdOf(UUID ownerId) {
        return walletRepository
                .walletIdOfOwner(ownerId)
                .orElseThrow(
                        () ->
                                new NotFoundException(
                                        "WALLET_NOT_FOUND",
                                        "Wallet not found for owner " + ownerId));
    }

    /**
     * Money rule: a hold moves money available -> held, never above the available balance. The
     * balance check runs under the wallet row lock, so two concurrent holds cannot both pass (hard
     * case 4). A rejected hold rolls the transaction back and appends nothing.
     */
    @Override
    @Transactional
    public UUID hold(UUID walletId, Money amount, String paymentRef) {
        requireLockedWallet(walletId);
        Wallet wallet = walletRepository.balances(walletId);
        LedgerLine line = wallet.placeHold(amount, paymentRef);
        UUID holdId = walletRepository.saveHold(walletId, amount, paymentRef);
        UUID entryId = walletRepository.append(walletId, line, holdId);
        publishMoneyMoved(walletId, entryId, line.type(), amount, paymentRef);
        return holdId;
    }

    /**
     * Money rule: capture spends held money (held -> gone). Capturing an already CAPTURED hold is a
     * no-op (retry-safe); capturing a RELEASED hold is a conflict (plan D5).
     */
    @Override
    @Transactional
    public void capture(UUID holdId) {
        finishHold(holdId, HoldStatus.CAPTURED);
    }

    /**
     * Money rule: release returns held money to available (held -> available). Releasing an already
     * RELEASED hold is a no-op (retry-safe); releasing a CAPTURED hold is a conflict (plan D5).
     * Released money is never available for capture afterwards.
     */
    @Override
    @Transactional
    public void release(UUID holdId) {
        finishHold(holdId, HoldStatus.RELEASED);
    }

    /**
     * Money rule: a credit adds positive money to available. Only TOP_UP, FEE_INCOME, COMMISSION
     * and REFUND may credit (plan D10); holds/captures/releases have their own methods. The wallet
     * row lock serialises credits with holds on the same wallet.
     */
    @Override
    @Transactional
    public void credit(UUID walletId, Money amount, LedgerEntryType type, String reference) {
        LedgerLine line =
                LedgerLine.credit(type, amount, reference); // validates type and amount (D10)
        requireLockedWallet(walletId);
        UUID entryId = walletRepository.append(walletId, line, null);
        publishMoneyMoved(walletId, entryId, line.type(), amount, reference);
    }

    /** Shared capture/release path: lock the wallet, then re-read the hold under the lock (D3). */
    private void finishHold(UUID holdId, HoldStatus target) {
        HoldRecord hold = requireHold(holdId);
        requireLockedWallet(hold.walletId());
        // Re-read under the wallet lock: a concurrent capture/release may have committed while
        // we waited for the lock. This re-read is what makes capture/release idempotent (D5).
        // findHold reads plain column values from the database (see JpaWalletRepositoryAdapter),
        // so this cannot return the stale entity Hibernate loaded before the lock.
        HoldRecord locked = requireHold(holdId);
        if (locked.status() == target) {
            return; // already in this final state: retry-safe no-op, no second ledger entry
        }
        if (locked.status() != HoldStatus.ACTIVE) {
            throw new ConflictException(
                    "HOLD_ALREADY_FINAL", "Hold " + holdId + " is already " + locked.status());
        }
        walletRepository.markHold(holdId, target);
        LedgerLine line =
                target == HoldStatus.CAPTURED
                        ? LedgerLine.capture(locked.amount(), locked.reference())
                        : LedgerLine.release(locked.amount(), locked.reference());
        UUID entryId = walletRepository.append(locked.walletId(), line, holdId);
        publishMoneyMoved(
                locked.walletId(), entryId, line.type(), locked.amount(), locked.reference());
    }

    private void requireLockedWallet(UUID walletId) {
        if (!walletRepository.lockWallet(walletId)) {
            throw new NotFoundException("WALLET_NOT_FOUND", "Wallet not found: " + walletId);
        }
    }

    private HoldRecord requireHold(UUID holdId) {
        return walletRepository
                .findHold(holdId)
                .orElseThrow(
                        () -> new NotFoundException("HOLD_NOT_FOUND", "Hold not found: " + holdId));
    }

    private void publishMoneyMoved(
            UUID walletId, UUID entryId, LedgerEntryType type, Money amount, String reference) {
        // amount is always the positive movement (plan D9); the event's entryType is the enum name.
        publisher.publishEvent(
                new MoneyMoved(
                        walletId,
                        entryId,
                        type.name(),
                        amount,
                        reference,
                        currentActor.current(),
                        Instant.now()));
    }
}
