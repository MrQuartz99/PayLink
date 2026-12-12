package com.paylink.payments.domain;

import com.paylink.shared.Money;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Immutable domain entity representing a quoted bill inquiry (FR-8). */
public record BillInquiry(
        UUID id,
        String reference,
        UUID customerId,
        UUID serviceId,
        String billerCode,
        String accountNumber,
        String customerName,
        Map<String, String> inputs,
        Money billAmount,
        Money fee,
        Money total,
        Instant expiresAt,
        Instant createdAt) {

    public BillInquiry {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(reference, "reference must not be null");
        Objects.requireNonNull(customerId, "customerId must not be null");
        Objects.requireNonNull(serviceId, "serviceId must not be null");
        Objects.requireNonNull(billerCode, "billerCode must not be null");
        Objects.requireNonNull(accountNumber, "accountNumber must not be null");
        inputs = inputs == null ? Map.of() : Map.copyOf(inputs);
        Objects.requireNonNull(billAmount, "billAmount must not be null");
        Objects.requireNonNull(fee, "fee must not be null");
        Objects.requireNonNull(total, "total must not be null");
        Objects.requireNonNull(expiresAt, "expiresAt must not be null");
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
        if (!expiresAt.isAfter(createdAt)) {
            throw new IllegalArgumentException("expiresAt must be after createdAt");
        }
    }

    public boolean isExpired(Instant at) {
        Objects.requireNonNull(at, "at must not be null");
        return !at.isBefore(expiresAt);
    }
}
