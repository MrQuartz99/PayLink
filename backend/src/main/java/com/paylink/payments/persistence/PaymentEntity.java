package com.paylink.payments.persistence;

import com.paylink.payments.PaymentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Persistence entity for {@code payments.payment}. */
@Entity
@Table(schema = "payments", name = "payment")
public class PaymentEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "reference", nullable = false, unique = true, length = 40)
    private String reference;

    @Column(name = "inquiry_id", nullable = false)
    private UUID inquiryId;

    @Column(name = "payer_wallet_id", nullable = false)
    private UUID payerWalletId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "agent_id")
    private UUID agentId;

    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    @Column(name = "biller_code", nullable = false, length = 20)
    private String billerCode;

    @Column(name = "account_number", nullable = false, length = 60)
    private String accountNumber;

    @Column(name = "bill_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal billAmount;

    @Column(name = "fee", nullable = false, precision = 19, scale = 2)
    private BigDecimal fee;

    @Column(name = "total", nullable = false, precision = 19, scale = 2)
    private BigDecimal total;

    @Column(name = "agent_commission", nullable = false, precision = 19, scale = 2)
    private BigDecimal agentCommission;

    @Column(name = "commission_paid", nullable = false)
    private boolean commissionPaid;

    @Column(name = "hold_id")
    private UUID holdId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private PaymentStatus status;

    @Column(name = "biller_reference", length = 60)
    private String billerReference;

    @Column(name = "failure_reason", columnDefinition = "TEXT")
    private String failureReason;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentEntity() {}

    public PaymentEntity(
            UUID id,
            String reference,
            UUID inquiryId,
            UUID payerWalletId,
            UUID customerId,
            UUID agentId,
            UUID serviceId,
            String billerCode,
            String accountNumber,
            BigDecimal billAmount,
            BigDecimal fee,
            BigDecimal total,
            BigDecimal agentCommission,
            boolean commissionPaid,
            UUID holdId,
            PaymentStatus status,
            String billerReference,
            String failureReason,
            Instant createdAt,
            Instant updatedAt) {
        this.id = id;
        this.reference = reference;
        this.inquiryId = inquiryId;
        this.payerWalletId = payerWalletId;
        this.customerId = customerId;
        this.agentId = agentId;
        this.serviceId = serviceId;
        this.billerCode = billerCode;
        this.accountNumber = accountNumber;
        this.billAmount = billAmount;
        this.fee = fee;
        this.total = total;
        this.agentCommission = agentCommission;
        this.commissionPaid = commissionPaid;
        this.holdId = holdId;
        this.status = status;
        this.billerReference = billerReference;
        this.failureReason = failureReason;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public void updateState(
            UUID holdId,
            PaymentStatus status,
            String billerReference,
            String failureReason,
            BigDecimal agentCommission,
            boolean commissionPaid,
            Instant updatedAt) {
        this.holdId = holdId;
        this.status = status;
        this.billerReference = billerReference;
        this.failureReason = failureReason;
        this.agentCommission = agentCommission;
        this.commissionPaid = commissionPaid;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public UUID getInquiryId() {
        return inquiryId;
    }

    public UUID getPayerWalletId() {
        return payerWalletId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public UUID getAgentId() {
        return agentId;
    }

    public UUID getServiceId() {
        return serviceId;
    }

    public String getBillerCode() {
        return billerCode;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public BigDecimal getBillAmount() {
        return billAmount;
    }

    public BigDecimal getFee() {
        return fee;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public BigDecimal getAgentCommission() {
        return agentCommission;
    }

    public boolean isCommissionPaid() {
        return commissionPaid;
    }

    public UUID getHoldId() {
        return holdId;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getBillerReference() {
        return billerReference;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
