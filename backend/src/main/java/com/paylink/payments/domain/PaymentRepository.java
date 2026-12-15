package com.paylink.payments.domain;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Domain repository port for persisting {@link Payment} aggregates and querying history/totals. */
public interface PaymentRepository {

    void save(Payment payment);

    Optional<Payment> findById(UUID id);

    Optional<Payment> findByReference(String reference);

    /** Loads a payment with a row lock (SELECT ... FOR UPDATE) for serialized settlement. */
    default Optional<Payment> findByReferenceForUpdate(String reference) {
        return findByReference(reference);
    }

    Money sumPaidOrInFlightSince(UUID customerId, Instant since);

    int countRecentPaymentsSince(UUID customerId, Instant since);

    List<Payment> findByCustomerId(UUID customerId, int page, int size);

    long countByCustomerId(UUID customerId);

    default List<Payment> search(
            String referenceQuery,
            com.paylink.payments.PaymentStatus status,
            String billerCode,
            int page,
            int size) {
        return List.of();
    }

    default long countSearch(
            String referenceQuery, com.paylink.payments.PaymentStatus status, String billerCode) {
        return 0;
    }

    default List<Payment> findCreatedBetween(Instant startInclusive, Instant endExclusive) {
        return List.of();
    }
}
