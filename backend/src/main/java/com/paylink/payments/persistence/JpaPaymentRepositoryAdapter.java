package com.paylink.payments.persistence;

import com.paylink.payments.PaymentStatus;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentEvent;
import com.paylink.payments.domain.PaymentRepository;
import com.paylink.shared.Money;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** JPA adapter implementing {@link PaymentRepository}. */
@Repository
public class JpaPaymentRepositoryAdapter implements PaymentRepository {

    private static final Set<PaymentStatus> DAILY_LIMIT_STATUSES =
            EnumSet.of(
                    PaymentStatus.FUNDS_HELD,
                    PaymentStatus.SENT_TO_BILLER,
                    PaymentStatus.UNKNOWN,
                    PaymentStatus.COMPLETED);

    private final PaymentJpaRepository paymentJpaRepository;
    private final PaymentEventJpaRepository eventJpaRepository;

    public JpaPaymentRepositoryAdapter(
            PaymentJpaRepository paymentJpaRepository,
            PaymentEventJpaRepository eventJpaRepository) {
        this.paymentJpaRepository = paymentJpaRepository;
        this.eventJpaRepository = eventJpaRepository;
    }

    @Override
    public void save(Payment payment) {
        PaymentEntity entity =
                paymentJpaRepository
                        .findById(payment.id())
                        .map(
                                existing -> {
                                    existing.updateState(
                                            payment.holdId(),
                                            payment.status(),
                                            payment.billerReference(),
                                            payment.failureReason(),
                                            payment.agentCommission().amount(),
                                            payment.commissionPaid(),
                                            payment.updatedAt());
                                    return existing;
                                })
                        .orElseGet(
                                () ->
                                        new PaymentEntity(
                                                payment.id(),
                                                payment.reference(),
                                                payment.inquiryId(),
                                                payment.payerWalletId(),
                                                payment.customerId(),
                                                payment.agentId(),
                                                payment.serviceId(),
                                                payment.billerCode(),
                                                payment.accountNumber(),
                                                payment.billAmount().amount(),
                                                payment.fee().amount(),
                                                payment.total().amount(),
                                                payment.agentCommission().amount(),
                                                payment.commissionPaid(),
                                                payment.holdId(),
                                                payment.status(),
                                                payment.billerReference(),
                                                payment.failureReason(),
                                                payment.createdAt(),
                                                payment.updatedAt()));
        paymentJpaRepository.save(entity);

        List<PaymentEvent> newEvents = payment.uncommittedEvents();
        if (!newEvents.isEmpty()) {
            List<PaymentEventEntity> eventEntities =
                    newEvents.stream()
                            .map(
                                    e ->
                                            new PaymentEventEntity(
                                                    e.id(),
                                                    e.paymentId(),
                                                    e.fromStatus(),
                                                    e.toStatus(),
                                                    e.reason(),
                                                    e.occurredAt()))
                            .toList();
            eventJpaRepository.saveAll(eventEntities);
            payment.clearUncommittedEvents();
        }
    }

    @Override
    public Optional<Payment> findById(UUID id) {
        return paymentJpaRepository.findById(id).map(this::toDomain);
    }

    @Override
    public Optional<Payment> findByReference(String reference) {
        return paymentJpaRepository.findByReference(reference).map(this::toDomain);
    }

    @Override
    public Optional<Payment> findByReferenceForUpdate(String reference) {
        return paymentJpaRepository.findByReferenceForUpdate(reference).map(this::toDomain);
    }

    @Override
    public Money sumPaidOrInFlightSince(UUID customerId, Instant since) {
        BigDecimal sum =
                paymentJpaRepository.sumBillAmountSince(customerId, since, DAILY_LIMIT_STATUSES);
        return Money.of(sum == null ? BigDecimal.ZERO : sum);
    }

    @Override
    public int countRecentPaymentsSince(UUID customerId, Instant since) {
        return (int)
                paymentJpaRepository.countRecentExcludingStatus(
                        customerId, since, PaymentStatus.REJECTED);
    }

    @Override
    public List<Payment> findByCustomerId(UUID customerId, int page, int size) {
        return paymentJpaRepository
                .findByCustomerIdOrderByCreatedAtDesc(customerId, PageRequest.of(page, size))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countByCustomerId(UUID customerId) {
        return paymentJpaRepository.countByCustomerId(customerId);
    }

    @Override
    public List<Payment> search(
            String referenceQuery, PaymentStatus status, String billerCode, int page, int size) {
        String referencePattern = normalizeReferencePattern(referenceQuery);
        String normalizedBiller = normalizeBillerCode(billerCode);
        return paymentJpaRepository
                .search(referencePattern, status, normalizedBiller, PageRequest.of(page, size))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public long countSearch(String referenceQuery, PaymentStatus status, String billerCode) {
        return paymentJpaRepository.countSearch(
                normalizeReferencePattern(referenceQuery), status, normalizeBillerCode(billerCode));
    }

    @Override
    public List<Payment> findCreatedBetween(Instant startInclusive, Instant endExclusive) {
        return paymentJpaRepository.findCreatedBetween(startInclusive, endExclusive).stream()
                .map(this::toDomain)
                .toList();
    }

    private static String normalizeReferencePattern(String value) {
        return value == null || value.isBlank()
                ? ""
                : "%" + value.trim().toLowerCase(Locale.ROOT) + "%";
    }

    private static String normalizeBillerCode(String value) {
        return value == null || value.isBlank() ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private Payment toDomain(PaymentEntity entity) {
        List<PaymentEvent> events =
                eventJpaRepository.findByPaymentIdOrderByOccurredAtAsc(entity.getId()).stream()
                        .map(
                                e ->
                                        new PaymentEvent(
                                                e.getId(),
                                                e.getPaymentId(),
                                                e.getFromStatus(),
                                                e.getToStatus(),
                                                e.getReason(),
                                                e.getOccurredAt()))
                        .toList();
        return Payment.reconstitute(
                entity.getId(),
                entity.getReference(),
                entity.getInquiryId(),
                entity.getPayerWalletId(),
                entity.getCustomerId(),
                entity.getAgentId(),
                entity.getServiceId(),
                entity.getBillerCode(),
                entity.getAccountNumber(),
                Money.of(entity.getBillAmount()),
                Money.of(entity.getFee()),
                Money.of(entity.getTotal()),
                Money.of(entity.getAgentCommission()),
                entity.isCommissionPaid(),
                entity.getHoldId(),
                entity.getStatus(),
                entity.getBillerReference(),
                entity.getFailureReason(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                events);
    }
}
