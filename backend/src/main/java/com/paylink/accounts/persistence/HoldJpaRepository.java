package com.paylink.accounts.persistence;

import com.paylink.accounts.domain.HoldStatus;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence layer Spring Data repository for {@link HoldEntity}. */
public interface HoldJpaRepository extends JpaRepository<HoldEntity, UUID> {

    /**
     * Reads one hold as plain column values from the database, using a projection (the same pattern
     * as {@link LedgerEntryJpaRepository.BalanceProjection}). This deliberately does NOT return the
     * managed entity: {@code findById} would hand back the first-level-cache copy loaded earlier in
     * the same transaction, which can be stale after a concurrent transaction finishes the hold.
     */
    interface HoldProjection {
        UUID getId();

        UUID getWalletId();

        BigDecimal getAmount();

        String getReference();

        HoldStatus getStatus();
    }

    @Query(
            "select h.id as id, h.walletId as walletId, h.amount as amount,"
                    + " h.reference as reference, h.status as status"
                    + " from HoldEntity h where h.id = :holdId")
    Optional<HoldProjection> findScalarById(@Param("holdId") UUID holdId);
}
