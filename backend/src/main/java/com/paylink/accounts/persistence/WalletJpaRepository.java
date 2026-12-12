package com.paylink.accounts.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence layer Spring Data repository for {@link WalletEntity}. */
public interface WalletJpaRepository extends JpaRepository<WalletEntity, UUID> {

    /**
     * Locks the wallet row for the rest of the transaction (ADR-0001 decision 6, plan D4). A native
     * query, so the SQL really is {@code SELECT ... FOR UPDATE} and not Hibernate's {@code FOR NO
     * KEY UPDATE}.
     */
    @Query(value = "SELECT id FROM accounts.wallet WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<UUID> lockById(@Param("id") UUID id);

    Optional<WalletEntity> findByOwnerId(UUID ownerId);
}
