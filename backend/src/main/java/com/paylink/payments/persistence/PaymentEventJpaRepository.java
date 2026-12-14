package com.paylink.payments.persistence;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link PaymentEventEntity}. */
public interface PaymentEventJpaRepository extends JpaRepository<PaymentEventEntity, UUID> {

    List<PaymentEventEntity> findByPaymentIdOrderByOccurredAtAsc(UUID paymentId);
}
