package com.paylink.accounts;

import com.paylink.accounts.domain.LedgerLine;
import com.paylink.audit.MoneyMoved;
import com.paylink.shared.ConflictException;
import com.paylink.shared.Money;
import com.paylink.shared.NotFoundException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Thread-safe in-memory fake: this fake mirrors the real behaviour of {@link WalletService}; the
 * owner (Member A) keeps it in sync.
 */
public class FakeWalletService implements WalletService {

    private enum HoldStatus {
        ACTIVE,
        CAPTURED,
        RELEASED
    }

    private static final class WalletState {
        final UUID walletId;
        Money available;
        Money held = Money.zero();

        WalletState(UUID walletId, Money available) {
            this.walletId = walletId;
            this.available = available;
        }
    }

    private static final class HoldState {
        final UUID walletId;
        final Money amount;
        final String paymentRef;
        HoldStatus status = HoldStatus.ACTIVE;

        HoldState(UUID walletId, Money amount, String paymentRef) {
            this.walletId = walletId;
            this.amount = amount;
            this.paymentRef = paymentRef;
        }
    }

    private final Map<UUID, WalletState> walletsById = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> walletIdByOwner = new ConcurrentHashMap<>();
    private final Map<UUID, HoldState> holdsById = new ConcurrentHashMap<>();
    private final List<MoneyMoved> events = new CopyOnWriteArrayList<>();

    public UUID openWallet(UUID ownerId, Money initialAvailable) {
        UUID walletId = UUID.randomUUID();
        WalletState state = new WalletState(walletId, initialAvailable);
        walletsById.put(walletId, state);
        walletIdByOwner.put(ownerId, walletId);
        if (!initialAvailable.isZero()) {
            recordMoved(walletId, LedgerEntryType.TOP_UP, initialAvailable, "OPENING");
        }
        return walletId;
    }

    @Override
    public WalletBalance balanceOf(UUID walletId) {
        WalletState state = requireWallet(walletId);
        synchronized (state) {
            return new WalletBalance(state.walletId, state.available, state.held);
        }
    }

    @Override
    public UUID walletIdOf(UUID ownerId) {
        UUID walletId = walletIdByOwner.get(ownerId);
        if (walletId == null) {
            throw new NotFoundException(
                    "WALLET_NOT_FOUND", "Wallet not found for owner " + ownerId);
        }
        return walletId;
    }

    @Override
    public UUID hold(UUID walletId, Money amount, String paymentRef) {
        WalletState state = requireWallet(walletId);
        synchronized (state) {
            // Same validation order as the real service: positive amount, then enough funds.
            if (amount.isZero() || amount.isNegative()) {
                throw new IllegalArgumentException("amount must be positive: " + amount);
            }
            if (amount.isGreaterThan(state.available)) {
                throw new InsufficientFundsException(
                        "Insufficient available balance: " + state.available + " < " + amount);
            }
            state.available = state.available.subtract(amount);
            state.held = state.held.add(amount);
            UUID holdId = UUID.randomUUID();
            holdsById.put(holdId, new HoldState(walletId, amount, paymentRef));
            recordMoved(walletId, LedgerEntryType.HOLD, amount, paymentRef);
            return holdId;
        }
    }

    @Override
    public void capture(UUID holdId) {
        HoldState hold = requireHold(holdId);
        WalletState state = requireWallet(hold.walletId);
        synchronized (state) {
            if (hold.status == HoldStatus.CAPTURED) {
                return; // capture of a CAPTURED hold is a retry-safe no-op (plan D5)
            }
            if (hold.status == HoldStatus.RELEASED) {
                // Released money must never silently become spent money (plan D5).
                throw new ConflictException(
                        "HOLD_ALREADY_FINAL", "Hold " + holdId + " is already RELEASED");
            }
            hold.status = HoldStatus.CAPTURED;
            state.held = state.held.subtract(hold.amount);
            recordMoved(hold.walletId, LedgerEntryType.CAPTURE, hold.amount, hold.paymentRef);
        }
    }

    @Override
    public void release(UUID holdId) {
        HoldState hold = requireHold(holdId);
        WalletState state = requireWallet(hold.walletId);
        synchronized (state) {
            if (hold.status == HoldStatus.RELEASED) {
                return; // release of a RELEASED hold is a retry-safe no-op (plan D5)
            }
            if (hold.status == HoldStatus.CAPTURED) {
                // Spent money must never silently come back as available (plan D5).
                throw new ConflictException(
                        "HOLD_ALREADY_FINAL", "Hold " + holdId + " is already CAPTURED");
            }
            hold.status = HoldStatus.RELEASED;
            state.held = state.held.subtract(hold.amount);
            state.available = state.available.add(hold.amount);
            recordMoved(hold.walletId, LedgerEntryType.HOLD_RELEASE, hold.amount, hold.paymentRef);
        }
    }

    @Override
    public void credit(UUID walletId, Money amount, LedgerEntryType type, String reference) {
        // Reuse the real validation (plan D10): allowed credit types and a positive amount.
        // The returned line is discarded; the fake keeps its own simple state.
        LedgerLine.credit(type, amount, reference);
        WalletState state = requireWallet(walletId);
        synchronized (state) {
            state.available = state.available.add(amount);
            recordMoved(walletId, type, amount, reference);
        }
    }

    public List<MoneyMoved> moneyMoved() {
        return List.copyOf(events);
    }

    private WalletState requireWallet(UUID walletId) {
        WalletState state = walletsById.get(walletId);
        if (state == null) {
            throw new NotFoundException("WALLET_NOT_FOUND", "Wallet not found: " + walletId);
        }
        return state;
    }

    private HoldState requireHold(UUID holdId) {
        HoldState hold = holdsById.get(holdId);
        if (hold == null) {
            throw new NotFoundException("HOLD_NOT_FOUND", "Hold not found: " + holdId);
        }
        return hold;
    }

    private void recordMoved(UUID walletId, LedgerEntryType type, Money amount, String reference) {
        events.add(
                new MoneyMoved(
                        walletId,
                        UUID.randomUUID(),
                        type.name(),
                        amount,
                        reference,
                        "fake",
                        Instant.now()));
    }
}
