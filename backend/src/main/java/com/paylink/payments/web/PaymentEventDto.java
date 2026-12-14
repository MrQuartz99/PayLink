package com.paylink.payments.web;

import com.paylink.payments.PaymentStatus;
import com.paylink.payments.domain.PaymentEvent;
import java.time.Instant;
import java.util.UUID;

/** Timeline event DTO matching the frontend {@code PaymentEventDto} contract. */
public record PaymentEventDto(UUID id, PaymentStatus status, String note, Instant occurredAt) {

    public static PaymentEventDto from(PaymentEvent event) {
        return new PaymentEventDto(
                event.id(), event.toStatus(), event.reason(), event.occurredAt());
    }
}
