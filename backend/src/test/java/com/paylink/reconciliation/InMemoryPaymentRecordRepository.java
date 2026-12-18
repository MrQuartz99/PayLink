package com.paylink.reconciliation;

import com.paylink.reconciliation.domain.PaymentRecord;
import com.paylink.reconciliation.domain.PaymentRecordRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** In-memory {@link PaymentRecordRepository} for unit tests. */
final class InMemoryPaymentRecordRepository implements PaymentRecordRepository {

    private final Map<String, PaymentRecord> store = new ConcurrentHashMap<>();

    @Override
    public PaymentRecord save(PaymentRecord record) {
        store.put(record.paymentRef(), record);
        return record;
    }

    @Override
    public Optional<PaymentRecord> findByPaymentRef(String paymentRef) {
        return Optional.ofNullable(store.get(paymentRef));
    }

    @Override
    public List<PaymentRecord> findCreatedBetween(Instant startInclusive, Instant endExclusive) {
        return store.values().stream()
                .filter(
                        r ->
                                !r.createdAt().isBefore(startInclusive)
                                        && r.createdAt().isBefore(endExclusive))
                .toList();
    }
}
