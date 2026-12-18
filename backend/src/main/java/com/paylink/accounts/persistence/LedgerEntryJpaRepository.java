package com.paylink.accounts.persistence;

import com.paylink.accounts.LedgerEntryType;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence layer Spring Data repository for {@link LedgerEntryEntity}. */
public interface LedgerEntryJpaRepository extends JpaRepository<LedgerEntryEntity, UUID> {

    /** SQL SUM() projection: the only way a balance is ever computed (no stored balance column). */
    interface BalanceProjection {
        BigDecimal getAvailable();

        BigDecimal getHeld();
    }

    @Query(
            "select coalesce(sum(e.availableDelta), 0) as available,"
                    + " coalesce(sum(e.heldDelta), 0) as held"
                    + " from LedgerEntryEntity e where e.walletId = :walletId")
    BalanceProjection sumsByWalletId(@Param("walletId") UUID walletId);

    /** Newest first; {@code id} is the stable tiebreak for equal timestamps (plan E16). */
    Page<LedgerEntryEntity> findByWalletIdOrderByCreatedAtDescIdAsc(
            UUID walletId, Pageable pageable);

    Page<LedgerEntryEntity> findByWalletIdAndTypeOrderByCreatedAtDescIdAsc(
            UUID walletId, LedgerEntryType type, Pageable pageable);

    boolean existsByWalletIdAndReference(UUID walletId, String reference);
}
