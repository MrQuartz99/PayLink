package com.paylink.payments.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Persistence entity for {@code payments.bill_inquiry}. */
@Entity
@Table(schema = "payments", name = "bill_inquiry")
public class BillInquiryEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "reference", nullable = false, unique = true, length = 40)
    private String reference;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "service_id", nullable = false)
    private UUID serviceId;

    @Column(name = "biller_code", nullable = false, length = 20)
    private String billerCode;

    @Column(name = "account_number", nullable = false, length = 60)
    private String accountNumber;

    @Column(name = "customer_name", length = 120)
    private String customerName;

    @Column(name = "inputs_json", nullable = false, columnDefinition = "TEXT")
    private String inputsJson;

    @Column(name = "bill_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal billAmount;

    @Column(name = "fee", nullable = false, precision = 19, scale = 2)
    private BigDecimal fee;

    @Column(name = "total", nullable = false, precision = 19, scale = 2)
    private BigDecimal total;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected BillInquiryEntity() {}

    public BillInquiryEntity(
            UUID id,
            String reference,
            UUID customerId,
            UUID serviceId,
            String billerCode,
            String accountNumber,
            String customerName,
            String inputsJson,
            BigDecimal billAmount,
            BigDecimal fee,
            BigDecimal total,
            Instant expiresAt,
            Instant createdAt) {
        this.id = id;
        this.reference = reference;
        this.customerId = customerId;
        this.serviceId = serviceId;
        this.billerCode = billerCode;
        this.accountNumber = accountNumber;
        this.customerName = customerName;
        this.inputsJson = inputsJson;
        this.billAmount = billAmount;
        this.fee = fee;
        this.total = total;
        this.expiresAt = expiresAt;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public String getReference() {
        return reference;
    }

    public UUID getCustomerId() {
        return customerId;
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

    public String getCustomerName() {
        return customerName;
    }

    public String getInputsJson() {
        return inputsJson;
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

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
