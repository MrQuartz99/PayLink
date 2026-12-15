package com.paylink.payments.application;

import com.paylink.accounts.LedgerEntryType;
import com.paylink.accounts.WalletService;
import com.paylink.audit.AdminActionPerformed;
import com.paylink.payments.domain.Payment;
import com.paylink.payments.domain.PaymentRepository;
import com.paylink.payments.domain.RefundRequest;
import com.paylink.payments.domain.RefundRequestRepository;
import com.paylink.shared.ConflictException;
import com.paylink.shared.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for customer-initiated refund requests and support approval/decline decisions
 * (FR-27 / ADR-0001 decision 4). Original payments remain {@code COMPLETED}.
 */
@Service
public class RefundService {

    private final PaymentRepository paymentRepository;
    private final RefundRequestRepository refundRequestRepository;
    private final WalletService walletService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public RefundService(
            PaymentRepository paymentRepository,
            RefundRequestRepository refundRequestRepository,
            WalletService walletService,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.paymentRepository = paymentRepository;
        this.refundRequestRepository = refundRequestRepository;
        this.walletService = walletService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    public RefundRequest requestRefund(UUID customerId, String paymentRef, String reason) {
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(paymentRef, "paymentRef must not be null");

        Payment payment =
                paymentRepository
                        .findByReference(paymentRef)
                        .filter(p -> p.customerId().equals(customerId))
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "PAYMENT_NOT_FOUND",
                                                "Payment not found: " + paymentRef));

        if (refundRequestRepository.findByPaymentId(payment.id()).isPresent()) {
            throw new ConflictException(
                    "REFUND_REQUEST_EXISTS",
                    "A refund request already exists for payment " + paymentRef);
        }

        RefundRequest request =
                RefundRequest.createForCompletedPayment(
                        payment, customerId, reason, clock.instant());
        refundRequestRepository.save(request);
        return request;
    }

    @Transactional
    public RefundRequest approveRefund(
            String paymentRef,
            String actorUsername,
            UUID reviewerId,
            String actorRole,
            String decisionReason) {
        Objects.requireNonNull(paymentRef, "paymentRef must not be null");
        Objects.requireNonNull(actorUsername, "actorUsername must not be null");
        Objects.requireNonNull(reviewerId, "reviewerId must not be null");
        Objects.requireNonNull(actorRole, "actorRole must not be null");

        Payment payment =
                paymentRepository
                        .findByReference(paymentRef)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "PAYMENT_NOT_FOUND",
                                                "Payment not found: " + paymentRef));

        RefundRequest request =
                refundRequestRepository
                        .findByPaymentIdForUpdate(payment.id())
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "REFUND_REQUEST_NOT_FOUND",
                                                "No refund request found for payment: "
                                                        + paymentRef));

        Instant now = clock.instant();
        boolean newlyApproved = request.approve(reviewerId, decisionReason, now);
        if (newlyApproved) {
            refundRequestRepository.save(request);
            walletService.credit(
                    payment.payerWalletId(),
                    payment.total(),
                    LedgerEntryType.REFUND,
                    payment.reference());
            eventPublisher.publishEvent(
                    new AdminActionPerformed(
                            actorUsername,
                            actorRole,
                            "REFUND_APPROVED",
                            "REFUND_REQUEST",
                            request.id().toString(),
                            request.decisionReason(),
                            now));
        }
        return request;
    }

    @Transactional
    public RefundRequest declineRefund(
            String paymentRef,
            String actorUsername,
            UUID reviewerId,
            String actorRole,
            String decisionReason) {
        Objects.requireNonNull(paymentRef, "paymentRef must not be null");
        Objects.requireNonNull(actorUsername, "actorUsername must not be null");
        Objects.requireNonNull(reviewerId, "reviewerId must not be null");
        Objects.requireNonNull(actorRole, "actorRole must not be null");

        Payment payment =
                paymentRepository
                        .findByReference(paymentRef)
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "PAYMENT_NOT_FOUND",
                                                "Payment not found: " + paymentRef));

        RefundRequest request =
                refundRequestRepository
                        .findByPaymentIdForUpdate(payment.id())
                        .orElseThrow(
                                () ->
                                        new NotFoundException(
                                                "REFUND_REQUEST_NOT_FOUND",
                                                "No refund request found for payment: "
                                                        + paymentRef));

        Instant now = clock.instant();
        boolean newlyDeclined = request.decline(reviewerId, decisionReason, now);
        if (newlyDeclined) {
            refundRequestRepository.save(request);
            eventPublisher.publishEvent(
                    new AdminActionPerformed(
                            actorUsername,
                            actorRole,
                            "REFUND_DECLINED",
                            "REFUND_REQUEST",
                            request.id().toString(),
                            request.decisionReason(),
                            now));
        }
        return request;
    }

    @Transactional(readOnly = true)
    public Optional<RefundRequest> findByPaymentId(UUID paymentId) {
        return refundRequestRepository.findByPaymentId(paymentId);
    }
}
