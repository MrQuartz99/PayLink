package com.paylink.reconciliation.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/** JPA entity mapping {@code reconciliation.payment_record}. */
@Entity
@Table(schema = "reconciliation", name = "payment_record")
public class PaymentRecordEntity {

    @Id
    @Column(name = "payment_ref", nullable = false, length = 80)
    private String paymentRef;

    @Column(name = "biller_code", nullable = false, length = 64)
    private String billerCode;

    @Column(name = "amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, length = 3)
    private String currency;

    @Column(name = "status", nullable = false, length = 32)
    private String status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentRecordEntity() {}

    public PaymentRecordEntity(
            String paymentRef,
            String billerCode,
            BigDecimal amount,
            String currency,
            String status,
            Instant createdAt,
            Instant occurredAt,
            Instant updatedAt) {
        this.paymentRef = paymentRef;
        this.billerCode = billerCode;
        this.amount = amount;
        this.currency = currency;
        this.status = status;
        this.createdAt = createdAt;
        this.occurredAt = occurredAt;
        this.updatedAt = updatedAt;
    }

    /** Overwrites the mutable fields with the latest event; the reference and createdAt stay. */
    public void applyEvent(
            String billerCode,
            BigDecimal amount,
            String currency,
            String status,
            Instant occurredAt,
            Instant updatedAt) {
        this.billerCode = billerCode;
        this.amount = amount;
        this.currency = currency;
        this.status = status;
        this.occurredAt = occurredAt;
        this.updatedAt = updatedAt;
    }

    public String getPaymentRef() {
        return paymentRef;
    }

    public String getBillerCode() {
        return billerCode;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
