package com.paylink.notifications;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Public event other modules can publish to request a notification without depending on
 * notification internals. It is captured into the transactional outbox exactly like payment events.
 * A {@code null} {@code recipient} lets the dispatcher resolve the customer's phone (SMS) or
 * customer id (PUSH) from {@code accounts}.
 */
public record NotificationRequested(
        UUID eventId,
        String templateCode,
        NotificationChannel channel,
        UUID customerId,
        String recipient,
        Map<String, String> variables,
        String correlationId,
        Instant occurredAt) {

    public NotificationRequested {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(templateCode, "templateCode must not be null");
        if (templateCode.isBlank()) {
            throw new IllegalArgumentException("templateCode must not be blank");
        }
        Objects.requireNonNull(channel, "channel must not be null");
        Objects.requireNonNull(customerId, "customerId must not be null");
        variables =
                variables == null
                        ? Map.of()
                        : Collections.unmodifiableMap(new LinkedHashMap<>(variables));
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    }
}
