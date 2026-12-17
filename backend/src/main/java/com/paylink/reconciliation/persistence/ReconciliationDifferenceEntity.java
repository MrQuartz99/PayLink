package com.paylink.reconciliation.persistence;

import com.paylink.reconciliation.DifferenceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** JPA entity mapping {@code reconciliation.reconciliation_difference}. */
@Entity
@Table(schema = "reconciliation", name = "reconciliation_difference")
public class ReconciliationDifferenceEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false)
    private ReconciliationReportEntity report;

    @Column(name = "payment_ref", nullable = false, length = 80)
    private String paymentRef;

    @Column(name = "biller_reference", length = 120)
    private String billerReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "difference_type", nullable = false, length = 32)
    private DifferenceType differenceType;

    @Column(name = "paylink_status", length = 32)
    private String paylinkStatus;

    @Column(name = "biller_status", length = 32)
    private String billerStatus;

    @Column(name = "paylink_amount", precision = 19, scale = 2)
    private BigDecimal paylinkAmount;

    @Column(name = "biller_amount", precision = 19, scale = 2)
    private BigDecimal billerAmount;

    @Column(name = "currency", length = 3)
    private String currency;

    @Column(name = "details", length = 500)
    private String details;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ReconciliationDifferenceEntity() {}

    public ReconciliationDifferenceEntity(
            UUID id,
            String paymentRef,
            String billerReference,
            DifferenceType differenceType,
            String paylinkStatus,
            String billerStatus,
            BigDecimal paylinkAmount,
            BigDecimal billerAmount,
            String currency,
            String details,
            Instant createdAt) {
        this.id = id;
        this.paymentRef = paymentRef;
        this.billerReference = billerReference;
        this.differenceType = differenceType;
        this.paylinkStatus = paylinkStatus;
        this.billerStatus = billerStatus;
        this.paylinkAmount = paylinkAmount;
        this.billerAmount = billerAmount;
        this.currency = currency;
        this.details = details;
        this.createdAt = createdAt;
    }

    void setReport(ReconciliationReportEntity report) {
        this.report = report;
    }

    public UUID getId() {
        return id;
    }

    public String getPaymentRef() {
        return paymentRef;
    }

    public String getBillerReference() {
        return billerReference;
    }

    public DifferenceType getDifferenceType() {
        return differenceType;
    }

    public String getPaylinkStatus() {
        return paylinkStatus;
    }

    public String getBillerStatus() {
        return billerStatus;
    }

    public BigDecimal getPaylinkAmount() {
        return paylinkAmount;
    }

    public BigDecimal getBillerAmount() {
        return billerAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getDetails() {
        return details;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
