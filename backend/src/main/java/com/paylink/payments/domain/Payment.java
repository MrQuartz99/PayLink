package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Payment domain aggregate whose lifecycle transitions are enforced exclusively through the {@link
 * PaymentState} state machine (Brief section 2.5).
 */
public final class Payment {

    private final UUID id;
    private final String reference;
    private final UUID inquiryId;
    private final UUID payerWalletId;
    private final UUID customerId;
    private final UUID agentId;
    private final UUID serviceId;
    private final String billerCode;
    private final String accountNumber;
    private final Money billAmount;
    private final Money fee;
    private final Money total;
    private final Money agentCommission;
    private final Instant createdAt;

    private PaymentStatus status;
    private UUID holdId;
    private String billerReference;
    private String failureReason;
    private boolean commissionPaid;
    private Instant updatedAt;

    private Payment(
            UUID id,
            String reference,
            UUID inquiryId,
            UUID payerWalletId,
            UUID customerId,
            UUID agentId,
            UUID serviceId,
            String billerCode,
            String accountNumber,
            Money billAmount,
            Money fee,
            Money total,
            Money agentCommission,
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

    public static Payment initiate(
            UUID id,
            String reference,
            UUID inquiryId,
            UUID payerWalletId,
            UUID customerId,
            UUID agentId,
            UUID serviceId,
            String billerCode,
            String accountNumber,
            Money billAmount,
            Money fee,
            Money total,
            Instant createdAt) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public static Payment reconstitute(
            UUID id,
            String reference,
            UUID inquiryId,
            UUID payerWalletId,
            UUID customerId,
            UUID agentId,
            UUID serviceId,
            String billerCode,
            String accountNumber,
            Money billAmount,
            Money fee,
            Money total,
            Money agentCommission,
            boolean commissionPaid,
            UUID holdId,
            PaymentStatus status,
            String billerReference,
            String failureReason,
            Instant createdAt,
            Instant updatedAt,
            List<PaymentEvent> existingEvents) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public void markFundsHeld(UUID holdId, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public void reject(String reason, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public void markSentToBiller(Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public void confirm(String billerReference, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public void fail(String reason, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public void markUnknown(String reason, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public void markRefunded(String reason, Instant at) {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public boolean isFinal() {
        throw new UnsupportedOperationException("not implemented yet");
    }

    public UUID id() {
        return id;
    }

    public String reference() {
        return reference;
    }

    public UUID inquiryId() {
        return inquiryId;
    }

    public UUID payerWalletId() {
        return payerWalletId;
    }

    public UUID customerId() {
        return customerId;
    }

    public UUID agentId() {
        return agentId;
    }

    public UUID serviceId() {
        return serviceId;
    }

    public String billerCode() {
        return billerCode;
    }

    public String accountNumber() {
        return accountNumber;
    }

    public Money billAmount() {
        return billAmount;
    }

    public Money fee() {
        return fee;
    }

    public Money total() {
        return total;
    }

    public Money agentCommission() {
        return agentCommission;
    }

    public boolean commissionPaid() {
        return commissionPaid;
    }

    public UUID holdId() {
        return holdId;
    }

    public PaymentStatus status() {
        return status;
    }

    public String billerReference() {
        return billerReference;
    }

    public String failureReason() {
        return failureReason;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public List<PaymentEvent> events() {
        throw new UnsupportedOperationException("not implemented yet");
    }
}
