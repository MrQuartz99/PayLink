package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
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
    private final Instant createdAt;
    private final List<PaymentEvent> events;
    private final List<PaymentEvent> uncommittedEvents;

    private PaymentStatus status;
    private UUID holdId;
    private String billerReference;
    private String failureReason;
    private Money agentCommission;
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
            Instant updatedAt,
            List<PaymentEvent> existingEvents,
            List<PaymentEvent> newEvents) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.reference = Objects.requireNonNull(reference, "reference must not be null");
        this.inquiryId = Objects.requireNonNull(inquiryId, "inquiryId must not be null");
        this.payerWalletId =
                Objects.requireNonNull(payerWalletId, "payerWalletId must not be null");
        this.customerId = Objects.requireNonNull(customerId, "customerId must not be null");
        this.agentId = agentId;
        this.serviceId = Objects.requireNonNull(serviceId, "serviceId must not be null");
        this.billerCode = Objects.requireNonNull(billerCode, "billerCode must not be null");
        this.accountNumber =
                Objects.requireNonNull(accountNumber, "accountNumber must not be null");
        this.billAmount = Objects.requireNonNull(billAmount, "billAmount must not be null");
        this.fee = Objects.requireNonNull(fee, "fee must not be null");
        this.total = Objects.requireNonNull(total, "total must not be null");
        this.agentCommission =
                Objects.requireNonNull(agentCommission, "agentCommission must not be null");
        this.commissionPaid = commissionPaid;
        this.holdId = holdId;
        this.status = Objects.requireNonNull(status, "status must not be null");
        this.billerReference = billerReference;
        this.failureReason = failureReason;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        this.events = new ArrayList<>(existingEvents);
        this.uncommittedEvents = new ArrayList<>(newEvents);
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
        validateAmounts(billAmount, fee, total);
        Objects.requireNonNull(createdAt, "createdAt must not be null");

        PaymentEvent initialEvent =
                new PaymentEvent(
                        UUID.randomUUID(),
                        id,
                        null,
                        PaymentStatus.INITIATED,
                        "Payment initiated",
                        createdAt);

        return new Payment(
                id,
                reference,
                inquiryId,
                payerWalletId,
                customerId,
                agentId,
                serviceId,
                billerCode,
                accountNumber,
                billAmount,
                fee,
                total,
                Money.zero(),
                false,
                null,
                PaymentStatus.INITIATED,
                null,
                null,
                createdAt,
                createdAt,
                List.of(initialEvent),
                List.of(initialEvent));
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
        return new Payment(
                id,
                reference,
                inquiryId,
                payerWalletId,
                customerId,
                agentId,
                serviceId,
                billerCode,
                accountNumber,
                billAmount,
                fee,
                total,
                agentCommission,
                commissionPaid,
                holdId,
                status,
                billerReference,
                failureReason,
                createdAt,
                updatedAt,
                existingEvents,
                List.of());
    }

    public void markFundsHeld(UUID holdId, Instant at) {
        state().onFundsHeld(this, holdId, at);
    }

    public void reject(String reason, Instant at) {
        state().onRejected(this, reason, at);
    }

    public void markSentToBiller(Instant at) {
        state().onSentToBiller(this, at);
    }

    public void confirm(String billerReference, Instant at) {
        state().onConfirmed(this, billerReference, at);
    }

    public void fail(String reason, Instant at) {
        state().onFailed(this, reason, at);
    }

    public void markUnknown(String reason, Instant at) {
        state().onTimeout(this, reason, at);
    }

    public void markRefunded(String reason, Instant at) {
        state().onRefunded(this, reason, at);
    }

    public boolean isFinal() {
        return state().isFinal();
    }

    /**
     * Records agent commission once for a {@link PaymentStatus#COMPLETED} agent payment (FR-17).
     * Returns {@code true} if newly recorded, or {@code false} if already paid (idempotent guard).
     */
    public boolean recordAgentCommission(Money commission) {
        Objects.requireNonNull(commission, "commission must not be null");
        if (this.status != PaymentStatus.COMPLETED) {
            throw new IllegalStateException(
                    "Agent commission may only be recorded for COMPLETED payments, was: "
                            + this.status);
        }
        if (this.agentId == null) {
            throw new IllegalStateException("Cannot record agent commission without an agentId");
        }
        if (commission.isNegative()) {
            throw new IllegalArgumentException("commission must not be negative: " + commission);
        }
        if (this.commissionPaid) {
            return false;
        }
        this.agentCommission = commission;
        this.commissionPaid = true;
        return true;
    }

    void applyFundsHeld(UUID holdId, Instant at) {
        this.holdId = Objects.requireNonNull(holdId, "holdId must not be null");
        recordTransition(PaymentStatus.FUNDS_HELD, "Funds held in wallet", at);
    }

    void applyRejection(String reason, Instant at) {
        this.failureReason = Objects.requireNonNull(reason, "reason must not be null");
        recordTransition(PaymentStatus.REJECTED, reason, at);
    }

    void applySentToBiller(Instant at) {
        recordTransition(PaymentStatus.SENT_TO_BILLER, "Payment request sent to biller", at);
    }

    void applyConfirmation(String billerReference, Instant at) {
        this.billerReference = billerReference;
        String note =
                billerReference == null
                        ? "Payment confirmed by biller"
                        : "Confirmed by biller (" + billerReference + ")";
        recordTransition(PaymentStatus.COMPLETED, note, at);
    }

    void applyFailure(String reason, Instant at) {
        this.failureReason = Objects.requireNonNull(reason, "reason must not be null");
        recordTransition(PaymentStatus.FAILED, reason, at);
    }

    void applyUnknown(String reason, Instant at) {
        recordTransition(PaymentStatus.UNKNOWN, reason, at);
    }

    void applyRefund(String reason, Instant at) {
        recordTransition(PaymentStatus.REFUNDED, reason, at);
    }

    private void recordTransition(PaymentStatus nextStatus, String reason, Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        PaymentStatus previous = this.status;
        this.status = nextStatus;
        this.updatedAt = at;
        PaymentEvent event =
                new PaymentEvent(UUID.randomUUID(), this.id, previous, nextStatus, reason, at);
        this.events.add(event);
        this.uncommittedEvents.add(event);
    }

    private static void validateAmounts(Money billAmount, Money fee, Money total) {
        Objects.requireNonNull(billAmount, "billAmount must not be null");
        Objects.requireNonNull(fee, "fee must not be null");
        Objects.requireNonNull(total, "total must not be null");
        if (billAmount.isZero() || billAmount.isNegative()) {
            throw new IllegalArgumentException("billAmount must be positive: " + billAmount);
        }
        if (fee.isNegative()) {
            throw new IllegalArgumentException("fee must not be negative: " + fee);
        }
        if (!billAmount.add(fee).equals(total)) {
            throw new IllegalArgumentException(
                    "total must equal billAmount + fee: "
                            + billAmount
                            + " + "
                            + fee
                            + " != "
                            + total);
        }
    }

    private PaymentState state() {
        return PaymentStates.forStatus(this.status);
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
        return List.copyOf(events);
    }

    public List<PaymentEvent> uncommittedEvents() {
        return List.copyOf(uncommittedEvents);
    }

    public void clearUncommittedEvents() {
        uncommittedEvents.clear();
    }
}
