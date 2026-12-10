package com.paylink.accounts.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence layer Spring Data repository for {@link UserAccountEntity}. */
public interface UserAccountJpaRepository extends JpaRepository<UserAccountEntity, UUID> {

    Optional<UserAccountEntity> findByUsername(String username);

    boolean existsByUsername(String username);
}
