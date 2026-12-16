package com.paylink.notifications.domain;

import com.paylink.notifications.NotificationChannel;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Broker/outbox payload for one logical notification event. A {@code null} {@code channel} fans out
 * to both SMS and PUSH; an explicit channel targets a single channel (used by {@code
 * NotificationRequested}).
 */
public record NotificationMessage(
        UUID eventId,
        String eventType,
        String templateCode,
        NotificationChannel channel,
        String correlationId,
        UUID customerId,
        String recipient,
        String reference,
        String billerCode,
        Map<String, String> variables,
        String occurredAt) {

    public NotificationMessage {
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(eventType, "eventType must not be null");
        Objects.requireNonNull(templateCode, "templateCode must not be null");
        Objects.requireNonNull(correlationId, "correlationId must not be null");
        Objects.requireNonNull(customerId, "customerId must not be null");
        variables =
                variables == null
                        ? Map.of()
                        : Collections.unmodifiableMap(new LinkedHashMap<>(variables));
        Objects.requireNonNull(occurredAt, "occurredAt must not be null");
    }
}
