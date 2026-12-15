package com.paylink.payments.persistence;

import com.paylink.payments.domain.RetryTask;
import com.paylink.payments.domain.RetryTaskRepository;
import com.paylink.payments.domain.RetryTaskStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** JPA adapter implementing {@link RetryTaskRepository}. */
@Repository
public class JpaRetryTaskRepositoryAdapter implements RetryTaskRepository {

    private final RetryTaskJpaRepository jpaRepository;

    public JpaRetryTaskRepositoryAdapter(RetryTaskJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void save(RetryTask task) {
        RetryTaskEntity entity =
                jpaRepository
                        .findById(task.id())
                        .map(
                                existing -> {
                                    existing.updateStatus(task.status(), task.updatedAt());
                                    return existing;
                                })
                        .orElseGet(
                                () ->
                                        new RetryTaskEntity(
                                                task.id(),
                                                task.paymentId(),
                                                task.paymentRef(),
                                                task.billerCode(),
                                                (short) task.attempt(),
                                                task.runAt(),
                                                task.status(),
                                                task.createdAt(),
                                                task.updatedAt()));
        jpaRepository.save(entity);
    }

    @Override
    public List<RetryTask> findDuePending(Instant now) {
        return jpaRepository
                .findByStatusAndRunAtLessThanEqualOrderByRunAtAsc(RetryTaskStatus.PENDING, now)
                .stream()
                .map(JpaRetryTaskRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    public List<RetryTask> findByPaymentId(UUID paymentId) {
        return jpaRepository.findByPaymentIdOrderByAttemptAsc(paymentId).stream()
                .map(JpaRetryTaskRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    public void cancelPendingForPayment(UUID paymentId, Instant now) {
        List<RetryTaskEntity> pending =
                jpaRepository.findByPaymentIdAndStatus(paymentId, RetryTaskStatus.PENDING);
        for (RetryTaskEntity entity : pending) {
            entity.updateStatus(RetryTaskStatus.CANCELLED, now);
        }
        if (!pending.isEmpty()) {
            jpaRepository.saveAll(pending);
        }
    }

    private static RetryTask toDomain(RetryTaskEntity entity) {
        return RetryTask.reconstitute(
                entity.getId(),
                entity.getPaymentId(),
                entity.getPaymentRef(),
                entity.getBillerCode(),
                entity.getAttempt(),
                entity.getRunAt(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt());
    }
}
