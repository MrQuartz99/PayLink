package com.paylink.accounts.persistence;

import com.paylink.accounts.domain.HoldRecord;
import com.paylink.accounts.domain.HoldStatus;
import com.paylink.accounts.domain.LedgerLine;
import com.paylink.accounts.domain.Wallet;
import com.paylink.accounts.domain.WalletOwnerType;
import com.paylink.accounts.domain.WalletRepository;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/**
 * Persistence outbound adapter: implements {@link WalletRepository} with Spring Data JPA and maps
 * entities to plain-Java domain types. {@link Money} becomes {@link BigDecimal} only here, at the
 * JPA boundary.
 */
@Repository
public class JpaWalletRepositoryAdapter implements WalletRepository {

    private final WalletJpaRepository walletJpaRepository;
    private final HoldJpaRepository holdJpaRepository;
    private final LedgerEntryJpaRepository ledgerEntryJpaRepository;

    public JpaWalletRepositoryAdapter(
            WalletJpaRepository walletJpaRepository,
            HoldJpaRepository holdJpaRepository,
            LedgerEntryJpaRepository ledgerEntryJpaRepository) {
        this.walletJpaRepository = walletJpaRepository;
        this.holdJpaRepository = holdJpaRepository;
        this.ledgerEntryJpaRepository = ledgerEntryJpaRepository;
    }

    @Override
    public boolean lockWallet(UUID walletId) {
        // SELECT ... FOR UPDATE on the wallet row (plan D4). Callers hold this lock for the
        // whole money movement, so concurrent holds on one wallet serialise here.
        return walletJpaRepository.lockById(walletId).isPresent();
    }

    @Override
    public boolean walletExists(UUID walletId) {
        return walletJpaRepository.existsById(walletId);
    }

    @Override
    public Optional<UUID> walletIdOfOwner(UUID ownerId) {
        return walletJpaRepository.findByOwnerId(ownerId).map(WalletEntity::getId);
    }

    @Override
    public Wallet balances(UUID walletId) {
        LedgerEntryJpaRepository.BalanceProjection sums =
                ledgerEntryJpaRepository.sumsByWalletId(walletId);
        return Wallet.ofBalances(walletId, toMoney(sums.getAvailable()), toMoney(sums.getHeld()));
    }

    @Override
    public Optional<HoldRecord> findHold(UUID holdId) {
        return holdJpaRepository.findById(holdId).map(this::toHoldRecord);
    }

    @Override
    public UUID saveHold(UUID walletId, Money amount, String reference) {
        HoldEntity hold = new HoldEntity(UUID.randomUUID(), walletId, amount.amount(), reference);
        // Flush now: the HOLD ledger line inserted next references this row (FK), whatever
        // order Hibernate would otherwise choose at commit time.
        holdJpaRepository.saveAndFlush(hold);
        return hold.getId();
    }

    @Override
    public void markHold(UUID holdId, HoldStatus status) {
        holdJpaRepository
                .findById(holdId)
                .ifPresent(
                        hold -> {
                            if (status == HoldStatus.CAPTURED) {
                                hold.markCaptured();
                            } else if (status == HoldStatus.RELEASED) {
                                hold.markReleased();
                            }
                        });
    }

    @Override
    public UUID append(UUID walletId, LedgerLine line, UUID holdId) {
        LedgerEntryEntity entry =
                new LedgerEntryEntity(
                        UUID.randomUUID(),
                        walletId,
                        line.type(),
                        line.availableDelta().amount(),
                        line.heldDelta().amount(),
                        line.reference(),
                        holdId,
                        Instant.now());
        // Flush now so the CHECK / FK / unique-index failures abort the transaction before
        // any MoneyMoved event is published.
        ledgerEntryJpaRepository.saveAndFlush(entry);
        return entry.getId();
    }

    @Override
    public UUID openWallet(UUID ownerId, WalletOwnerType type) {
        return walletJpaRepository
                .findByOwnerId(ownerId)
                .map(WalletEntity::getId)
                .orElseGet(
                        () -> {
                            WalletEntity wallet =
                                    new WalletEntity(UUID.randomUUID(), ownerId, type);
                            walletJpaRepository.saveAndFlush(wallet);
                            return wallet.getId();
                        });
    }

    private HoldRecord toHoldRecord(HoldEntity hold) {
        return new HoldRecord(
                hold.getId(),
                hold.getWalletId(),
                Money.of(hold.getAmount()),
                hold.getReference(),
                hold.getStatus());
    }

    private Money toMoney(BigDecimal value) {
        return value == null ? Money.zero() : Money.of(value);
    }
}
