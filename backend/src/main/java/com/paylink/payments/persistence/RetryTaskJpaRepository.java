package com.paylink.payments.persistence;

import com.paylink.payments.domain.RetryTaskStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link RetryTaskEntity}. */
public interface RetryTaskJpaRepository extends JpaRepository<RetryTaskEntity, UUID> {

    List<RetryTaskEntity> findByStatusAndRunAtLessThanEqualOrderByRunAtAsc(
            RetryTaskStatus status, Instant now);

    List<RetryTaskEntity> findByPaymentIdOrderByAttemptAsc(UUID paymentId);

    List<RetryTaskEntity> findByPaymentIdAndStatus(UUID paymentId, RetryTaskStatus status);
}
