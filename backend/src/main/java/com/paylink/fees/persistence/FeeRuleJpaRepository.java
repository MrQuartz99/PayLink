package com.paylink.fees.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Persistence layer Spring Data JPA repository for {@link FeeRuleEntity}. */
public interface FeeRuleJpaRepository extends JpaRepository<FeeRuleEntity, UUID> {

    @Query(
            "SELECT DISTINCT r FROM FeeRuleEntity r LEFT JOIN FETCH r.tiers "
                    + "WHERE r.serviceId = :serviceId AND r.active = true")
    Optional<FeeRuleEntity> findActiveWithTiersByServiceId(@Param("serviceId") UUID serviceId);
}
