package com.paylink.accounts.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence layer Spring Data repository for {@link StaffUserEntity}. */
public interface StaffUserJpaRepository extends JpaRepository<StaffUserEntity, UUID> {}
