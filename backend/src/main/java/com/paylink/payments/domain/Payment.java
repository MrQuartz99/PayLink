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
        Objects.requireNonNull(billAmount, "billAmount must not be null");
        Objects.requireNonNull(fee, "fee must not be null");
        Objects.requireNonNull(total, "total must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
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

    void applyFundsHeld(UUID holdId, Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        PaymentStatus previous = this.status;
        this.holdId = Objects.requireNonNull(holdId, "holdId must not be null");
        this.status = PaymentStatus.FUNDS_HELD;
        this.updatedAt = at;
        PaymentEvent event =
                new PaymentEvent(
                        UUID.randomUUID(),
                        this.id,
                        previous,
                        PaymentStatus.FUNDS_HELD,
                        "Funds held in wallet",
                        at);
        this.events.add(event);
        this.uncommittedEvents.add(event);
    }

    void applyRejection(String reason, Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        PaymentStatus previous = this.status;
        this.failureReason = reason;
        this.status = PaymentStatus.REJECTED;
        this.updatedAt = at;
        PaymentEvent event =
                new PaymentEvent(
                        UUID.randomUUID(), this.id, previous, PaymentStatus.REJECTED, reason, at);
        this.events.add(event);
        this.uncommittedEvents.add(event);
    }

    void applySentToBiller(Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        PaymentStatus previous = this.status;
        this.status = PaymentStatus.SENT_TO_BILLER;
        this.updatedAt = at;
        PaymentEvent event =
                new PaymentEvent(
                        UUID.randomUUID(),
                        this.id,
                        previous,
                        PaymentStatus.SENT_TO_BILLER,
                        "Payment request sent to biller",
                        at);
        this.events.add(event);
        this.uncommittedEvents.add(event);
    }

    void applyConfirmation(String billerReference, Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        PaymentStatus previous = this.status;
        this.billerReference = billerReference;
        this.status = PaymentStatus.COMPLETED;
        this.updatedAt = at;
        PaymentEvent event =
                new PaymentEvent(
                        UUID.randomUUID(),
                        this.id,
                        previous,
                        PaymentStatus.COMPLETED,
                        billerReference == null
                                ? "Payment confirmed by biller"
                                : "Confirmed by biller (" + billerReference + ")",
                        at);
        this.events.add(event);
        this.uncommittedEvents.add(event);
    }

    void applyFailure(String reason, Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        PaymentStatus previous = this.status;
        this.failureReason = reason;
        this.status = PaymentStatus.FAILED;
        this.updatedAt = at;
        PaymentEvent event =
                new PaymentEvent(
                        UUID.randomUUID(), this.id, previous, PaymentStatus.FAILED, reason, at);
        this.events.add(event);
        this.uncommittedEvents.add(event);
    }

    void applyUnknown(String reason, Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        PaymentStatus previous = this.status;
        this.status = PaymentStatus.UNKNOWN;
        this.updatedAt = at;
        PaymentEvent event =
                new PaymentEvent(
                        UUID.randomUUID(), this.id, previous, PaymentStatus.UNKNOWN, reason, at);
        this.events.add(event);
        this.uncommittedEvents.add(event);
    }

    void applyRefund(String reason, Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        PaymentStatus previous = this.status;
        this.status = PaymentStatus.REFUNDED;
        this.updatedAt = at;
        PaymentEvent event =
                new PaymentEvent(
                        UUID.randomUUID(), this.id, previous, PaymentStatus.REFUNDED, reason, at);
        this.events.add(event);
        this.uncommittedEvents.add(event);
    }

    private PaymentState state() {
        return switch (this.status) {
            case INITIATED -> new InitiatedState();
            case FUNDS_HELD -> new FundsHeldState();
            case SENT_TO_BILLER -> new SentToBillerState();
            case UNKNOWN -> new UnknownState();
            case COMPLETED -> new CompletedState();
            case FAILED -> new FailedState();
            case REJECTED -> new RejectedState();
            case REFUNDED -> new RefundedState();
        };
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
}
