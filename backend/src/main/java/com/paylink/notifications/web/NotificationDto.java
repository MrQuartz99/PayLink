package com.paylink.notifications.web;

import com.paylink.notifications.DeliveryStatus;
import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.domain.NotificationDelivery;
import java.time.Instant;
import java.util.UUID;

/**
 * One notification in the customer inbox. Deliberately omits the recipient (phone number) and the
 * provider's last error: the customer only needs to know what was sent and whether it arrived.
 */
public record NotificationDto(
        UUID id,
        NotificationChannel channel,
        String templateCode,
        String body,
        DeliveryStatus status,
        int attempts,
        String paymentRef,
        Instant createdAt,
        Instant sentAt) {

    public static NotificationDto from(NotificationDelivery delivery) {
        return new NotificationDto(
                delivery.id(),
                delivery.channel(),
                delivery.templateCode(),
                delivery.body(),
                delivery.status(),
                delivery.attemptCount(),
                delivery.correlationId(),
                delivery.createdAt(),
                delivery.sentAt());
    }
}
