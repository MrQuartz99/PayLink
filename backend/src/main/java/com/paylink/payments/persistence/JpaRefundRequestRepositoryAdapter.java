package com.paylink.payments.persistence;

import com.paylink.payments.domain.RefundRequest;
import com.paylink.payments.domain.RefundRequestRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

/** JPA adapter implementing {@link RefundRequestRepository}. */
@Repository
public class JpaRefundRequestRepositoryAdapter implements RefundRequestRepository {

    private final RefundRequestJpaRepository jpaRepository;

    public JpaRefundRequestRepositoryAdapter(RefundRequestJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public void save(RefundRequest request) {
        RefundRequestEntity entity =
                jpaRepository
                        .findById(request.id())
                        .map(
                                existing -> {
                                    existing.updateDecision(
                                            request.status(),
                                            truncate(request.decisionReason()),
                                            request.reviewedBy(),
                                            request.reviewedAt());
                                    return existing;
                                })
                        .orElseGet(
                                () ->
                                        new RefundRequestEntity(
                                                request.id(),
                                                request.paymentId(),
                                                request.status(),
                                                truncate(request.requestReason()),
                                                truncate(request.decisionReason()),
                                                request.requestedBy(),
                                                request.reviewedBy(),
                                                request.requestedAt(),
                                                request.reviewedAt()));
        jpaRepository.save(entity);
    }

    @Override
    public Optional<RefundRequest> findByPaymentId(UUID paymentId) {
        return jpaRepository
                .findByPaymentId(paymentId)
                .map(JpaRefundRequestRepositoryAdapter::toDomain);
    }

    @Override
    public Optional<RefundRequest> findByPaymentIdForUpdate(UUID paymentId) {
        return jpaRepository
                .findByPaymentIdForUpdate(paymentId)
                .map(JpaRefundRequestRepositoryAdapter::toDomain);
    }

    private static RefundRequest toDomain(RefundRequestEntity entity) {
        return RefundRequest.reconstitute(
                entity.getId(),
                entity.getPaymentId(),
                entity.getStatus(),
                entity.getRequestReason(),
                entity.getDecisionReason(),
                entity.getRequestedBy(),
                entity.getReviewedBy(),
                entity.getRequestedAt(),
                entity.getReviewedAt());
    }

    private static String truncate(String value) {
        if (value == null || value.length() <= 200) {
            return value;
        }
        return value.substring(0, 200);
    }
}
