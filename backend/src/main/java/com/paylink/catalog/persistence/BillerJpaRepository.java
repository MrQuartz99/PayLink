package com.paylink.catalog.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Persistence layer Spring Data JPA repository for {@link BillerEntity}. */
public interface BillerJpaRepository extends JpaRepository<BillerEntity, UUID> {

    List<BillerEntity> findByActiveTrueOrderByNameAsc();
}
