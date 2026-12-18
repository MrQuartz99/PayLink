package com.paylink.reconciliation.persistence;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link PaymentRecordEntity}. */
public interface PaymentRecordJpaRepository extends JpaRepository<PaymentRecordEntity, String> {

    List<PaymentRecordEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            Instant startInclusive, Instant endExclusive);
}
