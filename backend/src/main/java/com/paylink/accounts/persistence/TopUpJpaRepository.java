package com.paylink.accounts.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence layer Spring Data repository for {@link TopUpEntity}. */
public interface TopUpJpaRepository extends JpaRepository<TopUpEntity, UUID> {

    Optional<TopUpEntity> findByWalletIdAndIdempotencyKey(UUID walletId, String idempotencyKey);
}
