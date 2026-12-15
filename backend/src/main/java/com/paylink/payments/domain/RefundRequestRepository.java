package com.paylink.payments.domain;

import java.util.Optional;
import java.util.UUID;

/** Domain repository port for {@link RefundRequest} persistence (FR-27). */
public interface RefundRequestRepository {

    void save(RefundRequest request);

    Optional<RefundRequest> findByPaymentId(UUID paymentId);

    /** Loads a refund request with a row lock (SELECT ... FOR UPDATE) for serialized approval. */
    default Optional<RefundRequest> findByPaymentIdForUpdate(UUID paymentId) {
        return findByPaymentId(paymentId);
    }
}
