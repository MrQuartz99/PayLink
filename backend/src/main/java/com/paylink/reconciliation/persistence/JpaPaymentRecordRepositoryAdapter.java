package com.paylink.reconciliation.persistence;

import com.paylink.payments.PaymentStatus;
import com.paylink.reconciliation.domain.PaymentRecord;
import com.paylink.reconciliation.domain.PaymentRecordRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/**
 * JPA adapter implementing {@link PaymentRecordRepository}. Saving upserts by payment reference.
 */
@Repository
public class JpaPaymentRecordRepositoryAdapter implements PaymentRecordRepository {

    private final PaymentRecordJpaRepository jpaRepository;

    public JpaPaymentRecordRepositoryAdapter(PaymentRecordJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public PaymentRecord save(PaymentRecord record) {
        PaymentRecordEntity entity =
                jpaRepository
                        .findById(record.paymentRef())
                        .map(
                                existing -> {
                                    existing.applyEvent(
                                            record.billerCode(),
                                            record.amount(),
                                            record.currency(),
                                            record.status().name(),
                                            record.occurredAt(),
                                            record.updatedAt());
                                    return existing;
                                })
                        .orElseGet(
                                () ->
                                        new PaymentRecordEntity(
                                                record.paymentRef(),
                                                record.billerCode(),
                                                record.amount(),
                                                record.currency(),
                                                record.status().name(),
                                                record.createdAt(),
                                                record.occurredAt(),
                                                record.updatedAt()));
        return toDomain(jpaRepository.save(entity));
    }

    @Override
    public Optional<PaymentRecord> findByPaymentRef(String paymentRef) {
        return jpaRepository.findById(paymentRef).map(JpaPaymentRecordRepositoryAdapter::toDomain);
    }

    @Override
    public List<PaymentRecord> findCreatedBetween(Instant startInclusive, Instant endExclusive) {
        return jpaRepository
                .findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(startInclusive, endExclusive)
                .stream()
                .map(JpaPaymentRecordRepositoryAdapter::toDomain)
                .toList();
    }

    private static PaymentRecord toDomain(PaymentRecordEntity entity) {
        return new PaymentRecord(
                entity.getPaymentRef(),
                entity.getBillerCode(),
                entity.getAmount(),
                entity.getCurrency(),
                PaymentStatus.valueOf(entity.getStatus()),
                entity.getCreatedAt(),
                entity.getOccurredAt(),
                entity.getUpdatedAt());
    }
}
