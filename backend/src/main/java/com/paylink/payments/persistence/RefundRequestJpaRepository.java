package com.paylink.payments.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Spring Data JPA repository for {@link RefundRequestEntity}. */
public interface RefundRequestJpaRepository extends JpaRepository<RefundRequestEntity, UUID> {

    Optional<RefundRequestEntity> findByPaymentId(UUID paymentId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM RefundRequestEntity r WHERE r.paymentId = :paymentId")
    Optional<RefundRequestEntity> findByPaymentIdForUpdate(@Param("paymentId") UUID paymentId);
}
