package com.paylink.accounts.persistence;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence layer Spring Data repository for {@link AgentEntity}. */
public interface AgentJpaRepository extends JpaRepository<AgentEntity, UUID> {}
