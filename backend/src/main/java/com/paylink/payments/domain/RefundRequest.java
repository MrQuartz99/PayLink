package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import com.paylink.shared.BusinessRuleException;
import com.paylink.shared.ConflictException;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Separate refund request for a {@link PaymentStatus#COMPLETED} payment (FR-27 / ADR-0001 decision
 * 4). Approving or declining this request never mutates the original payment's {@code COMPLETED}
 * status.
 */
public final class RefundRequest {

    private final UUID id;
    private final UUID paymentId;
    private final String requestReason;
    private final UUID requestedBy;
    private final Instant requestedAt;

    private RefundStatus status;
    private String decisionReason;
    private UUID reviewedBy;
    private Instant reviewedAt;

    private RefundRequest(
            UUID id,
            UUID paymentId,
            RefundStatus status,
            String requestReason,
            String decisionReason,
            UUID requestedBy,
            UUID reviewedBy,
            Instant requestedAt,
            Instant reviewedAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.paymentId = Objects.requireNonNull(paymentId, "paymentId must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.requestReason = requireNonBlank(requestReason, "requestReason");
        this.decisionReason = decisionReason;
        this.requestedBy = Objects.requireNonNull(requestedBy, "requestedBy must not be null");
        this.reviewedBy = reviewedBy;
        this.requestedAt = Objects.requireNonNull(requestedAt, "requestedAt must not be null");
        this.reviewedAt = reviewedAt;
    }

    public static RefundRequest createForCompletedPayment(
            Payment payment, UUID customerId, String reason, Instant now) {
        Objects.requireNonNull(payment, "payment must not be null");
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(now, "now must not be null");
        if (payment.status() != PaymentStatus.COMPLETED) {
            throw new BusinessRuleException(
                    "PAYMENT_NOT_COMPLETED",
                    "Only COMPLETED payments can have a refund requested (current status: "
                            + payment.status()
                            + ")");
        }
        return new RefundRequest(
                UUID.randomUUID(),
                payment.id(),
                RefundStatus.PENDING,
                requireNonBlank(reason, "reason"),
                null,
                customerId,
                null,
                now,
                null);
    }

    public static RefundRequest reconstitute(
            UUID id,
            UUID paymentId,
            RefundStatus status,
            String requestReason,
            String decisionReason,
            UUID requestedBy,
            UUID reviewedBy,
            Instant requestedAt,
            Instant reviewedAt) {
        return new RefundRequest(
                id,
                paymentId,
                status,
                requestReason,
                decisionReason,
                requestedBy,
                reviewedBy,
                requestedAt,
                reviewedAt);
    }

    /**
     * Approves this refund request. Returns {@code true} if transitioned from {@code PENDING} to
     * {@code APPROVED}, or {@code false} if already {@code APPROVED} (idempotent guard). Throws
     * {@link ConflictException} if already {@code DECLINED}.
     */
    public boolean approve(UUID reviewerId, String decisionReason, Instant now) {
        Objects.requireNonNull(reviewerId, "reviewerId must not be null");
        Objects.requireNonNull(now, "now must not be null");
        String cleanReason = requireNonBlank(decisionReason, "reason");
        if (this.status == RefundStatus.APPROVED) {
            return false;
        }
        if (this.status == RefundStatus.DECLINED) {
            throw new ConflictException(
                    "REFUND_ALREADY_DECIDED", "Refund request has already been declined");
        }
        this.status = RefundStatus.APPROVED;
        this.reviewedBy = reviewerId;
        this.decisionReason = cleanReason;
        this.reviewedAt = now;
        return true;
    }

    /**
     * Declines this refund request. Returns {@code true} if transitioned from {@code PENDING} to
     * {@code DECLINED}, or {@code false} if already {@code DECLINED}. Throws {@link
     * ConflictException} if already {@code APPROVED}.
     */
    public boolean decline(UUID reviewerId, String decisionReason, Instant now) {
        Objects.requireNonNull(reviewerId, "reviewerId must not be null");
        Objects.requireNonNull(now, "now must not be null");
        String cleanReason = requireNonBlank(decisionReason, "reason");
        if (this.status == RefundStatus.DECLINED) {
            return false;
        }
        if (this.status == RefundStatus.APPROVED) {
            throw new ConflictException(
                    "REFUND_ALREADY_DECIDED", "Refund request has already been approved");
        }
        this.status = RefundStatus.DECLINED;
        this.reviewedBy = reviewerId;
        this.decisionReason = cleanReason;
        this.reviewedAt = now;
        return true;
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new BusinessRuleException("REASON_REQUIRED", field + " is required");
        }
        return value.trim();
    }

    public UUID id() {
        return id;
    }

    public UUID paymentId() {
        return paymentId;
    }

    public RefundStatus status() {
        return status;
    }

    public String requestReason() {
        return requestReason;
    }

    public String decisionReason() {
        return decisionReason;
    }

    public UUID requestedBy() {
        return requestedBy;
    }

    public UUID reviewedBy() {
        return reviewedBy;
    }

    public Instant requestedAt() {
        return requestedAt;
    }

    public Instant reviewedAt() {
        return reviewedAt;
    }
}
