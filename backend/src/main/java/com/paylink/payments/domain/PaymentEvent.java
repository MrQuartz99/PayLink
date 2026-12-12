package com.paylink.payments.domain;

import com.paylink.payments.PaymentStatus;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Immutable audit record of a single payment state transition. */
public record PaymentEvent(
        UUID id,
        UUID paymentId,
        PaymentStatus fromStatus,
        PaymentStatus toStatus,
        String reason,
        Instant occurredAt) {

    public PaymentEvent {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(paymentId, "paymentId must not be null");
        Objects.requireNonNull(toStatus, "toStatus must not be null");
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    }
}
