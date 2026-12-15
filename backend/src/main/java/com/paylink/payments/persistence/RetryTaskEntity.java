package com.paylink.payments.persistence;

import com.paylink.payments.domain.RetryTaskStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Persistence entity for {@code payments.retry_task} (V25). */
@Entity
@Table(schema = "payments", name = "retry_task")
public class RetryTaskEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "payment_id", nullable = false)
    private UUID paymentId;

    @Column(name = "payment_ref", nullable = false, length = 40)
    private String paymentRef;

    @Column(name = "biller_code", nullable = false, length = 20)
    private String billerCode;

    @Column(name = "attempt", nullable = false)
    private short attempt;

    @Column(name = "run_at", nullable = false)
    private Instant runAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 12)
    private RetryTaskStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RetryTaskEntity() {}

    public RetryTaskEntity(
            UUID id,
            UUID paymentId,
            String paymentRef,
            String billerCode,
            short attempt,
            Instant runAt,
            RetryTaskStatus status,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.paymentId = paymentId;
        this.paymentRef = paymentRef;
        this.billerCode = billerCode;
        this.attempt = attempt;
        this.runAt = runAt;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void updateStatus(RetryTaskStatus status, Instant updatedAt) {
        this.status = status;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPaymentId() {
        return paymentId;
    }

    public String getPaymentRef() {
        return paymentRef;
    }

    public String getBillerCode() {
        return billerCode;
    }

    public short getAttempt() {
        return attempt;
    }

    public Instant getRunAt() {
        return runAt;
    }

    public RetryTaskStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
