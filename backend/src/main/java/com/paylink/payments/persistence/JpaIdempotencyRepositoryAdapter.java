package com.paylink.payments.persistence;

import com.paylink.payments.domain.IdempotencyRecord;
import com.paylink.payments.domain.IdempotencyRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** JPA adapter implementing {@link IdempotencyRepository}. */
@Repository
public class JpaIdempotencyRepositoryAdapter implements IdempotencyRepository {

    private final IdempotencyRecordJpaRepository jpaRepository;

    public JpaIdempotencyRepositoryAdapter(IdempotencyRecordJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Optional<IdempotencyRecord> findByKey(String idempotencyKey) {
        return jpaRepository
                .findByIdempotencyKey(idempotencyKey)
                .map(
                        e ->
                                new IdempotencyRecord(
                                        e.getId(),
                                        e.getIdempotencyKey(),
                                        e.getRequestHash(),
                                        e.getPaymentId(),
                                        e.getCreatedAt()));
    }

    @Override
    public void save(IdempotencyRecord record) {
        jpaRepository.saveAndFlush(
                new IdempotencyRecordEntity(
                        record.id(),
                        record.idempotencyKey(),
                        record.requestHash(),
                        record.paymentId(),
                        record.createdAt()));
    }
}
