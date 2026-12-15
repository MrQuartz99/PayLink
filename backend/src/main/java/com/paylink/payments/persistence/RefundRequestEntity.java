package com.paylink.payments.persistence;

import com.paylink.payments.domain.RefundStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Persistence entity for {@code payments.refund_request} (V24). */
@Entity
@Table(schema = "payments", name = "refund_request")
public class RefundRequestEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "payment_id", nullable = false, unique = true)
    private UUID paymentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 10)
    private RefundStatus status;

    @Column(name = "request_reason", nullable = false, length = 200)
    private String requestReason;

    @Column(name = "decision_reason", length = 200)
    private String decisionReason;

    @Column(name = "requested_by", nullable = false)
    private UUID requestedBy;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    protected RefundRequestEntity() {}

    public RefundRequestEntity(
            UUID id,
            UUID paymentId,
            RefundStatus status,
            String requestReason,
            String decisionReason,
            UUID requestedBy,
            UUID reviewedBy,
            Instant requestedAt,
            Instant reviewedAt) {
        this.id = id;
        this.paymentId = paymentId;
        this.status = status;
        this.requestReason = requestReason;
        this.decisionReason = decisionReason;
        this.requestedBy = requestedBy;
        this.reviewedBy = reviewedBy;
        this.requestedAt = requestedAt;
        this.reviewedAt = reviewedAt;
    }

    public void updateDecision(
            RefundStatus status, String decisionReason, UUID reviewedBy, Instant reviewedAt) {
        this.status = status;
        this.decisionReason = decisionReason;
        this.reviewedBy = reviewedBy;
        this.reviewedAt = reviewedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public RefundStatus getStatus() {
        return status;
    }

    public String getRequestReason() {
        return requestReason;
    }

    public String getDecisionReason() {
        return decisionReason;
    }

    public UUID getRequestedBy() {
        return requestedBy;
    }

    public UUID getReviewedBy() {
        return reviewedBy;
    }

    public Instant getRequestedAt() {
        return requestedAt;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }
}
