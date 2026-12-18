package com.paylink.reconciliation.domain;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Domain repository port for reconciliation's payment read model, keyed by payment reference. */
public interface PaymentRecordRepository {

    PaymentRecord save(PaymentRecord record);

    Optional<PaymentRecord> findByPaymentRef(String paymentRef);

    /** Records first seen in {@code [startInclusive, endExclusive)}, by {@code createdAt}. */
    List<PaymentRecord> findCreatedBetween(Instant startInclusive, Instant endExclusive);
}
