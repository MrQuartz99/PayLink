package com.paylink.notifications.domain;

import com.paylink.notifications.DeliveryStatus;
import com.paylink.notifications.NotificationChannel;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Delivery aggregate for one channel of one notification event (FR-23). Attempts are bounded: the
 * final failure moves the delivery to {@code UNDELIVERED} and no further retry is allowed.
 */
public final class NotificationDelivery {

    private final UUID id;
    private final UUID eventId;
    private final String eventType;
    private final String correlationId;
    private final UUID customerId;
    private final String recipient;
    private final NotificationChannel channel;
    private final String templateCode;
    private final String body;
    private final Instant createdAt;

    private DeliveryStatus status;
    private int attemptCount;
    private String lastError;
    private Instant updatedAt;
    private Instant sentAt;

    private NotificationDelivery(
            UUID id,
            UUID eventId,
            String eventType,
            String correlationId,
            UUID customerId,
            String recipient,
            NotificationChannel channel,
            String templateCode,
            String body,
            DeliveryStatus status,
            int attemptCount,
            String lastError,
            Instant createdAt,
            Instant updatedAt,
            Instant sentAt) {
        this.id = Objects.requireNonNull(id, "id must not be null");
        this.eventId = Objects.requireNonNull(eventId, "eventId must not be null");
        this.eventType = Objects.requireNonNull(eventType, "eventType must not be null");
        this.correlationId =
                Objects.requireNonNull(correlationId, "correlationId must not be null");
        this.customerId = Objects.requireNonNull(customerId, "customerId must not be null");
        this.recipient = Objects.requireNonNull(recipient, "recipient must not be null");
        this.channel = Objects.requireNonNull(channel, "channel must not be null");
        this.templateCode = Objects.requireNonNull(templateCode, "templateCode must not be null");
        this.body = Objects.requireNonNull(body, "body must not be null");
        this.status = Objects.requireNonNull(status, "status must not be null");
        if (attemptCount < 0) {
            throw new IllegalArgumentException("attemptCount must not be negative");
        }
        this.attemptCount = attemptCount;
        this.lastError = lastError;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt must not be null");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt must not be null");
        this.sentAt = sentAt;
    }

    public static NotificationDelivery pending(
            UUID id,
            UUID eventId,
            String eventType,
            String correlationId,
            UUID customerId,
            String recipient,
            NotificationChannel channel,
            String templateCode,
            String body,
            Instant createdAt) {
        return new NotificationDelivery(
                id,
                eventId,
                eventType,
                correlationId,
                customerId,
                recipient,
                channel,
                templateCode,
                body,
                DeliveryStatus.PENDING,
                0,
                null,
                createdAt,
                createdAt,
                null);
    }

    public static NotificationDelivery reconstitute(
            UUID id,
            UUID eventId,
            String eventType,
            String correlationId,
            UUID customerId,
            String recipient,
            NotificationChannel channel,
            String templateCode,
            String body,
            DeliveryStatus status,
            int attemptCount,
            String lastError,
            Instant createdAt,
            Instant updatedAt,
            Instant sentAt) {
        return new NotificationDelivery(
                id,
                eventId,
                eventType,
                correlationId,
                customerId,
                recipient,
                channel,
                templateCode,
                body,
                status,
                attemptCount,
                lastError,
                createdAt,
                updatedAt,
                sentAt);
    }

    /**
     * Records a failed provider attempt. Intermediate failures transition to {@code RETRYING}; the
     * attempt that reaches {@code maxAttempts} transitions to terminal {@code UNDELIVERED}.
     */
    public void recordAttemptFailure(String error, int maxAttempts, Instant now) {
        Objects.requireNonNull(error, "error must not be null");
        Objects.requireNonNull(now, "now must not be null");
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1");
        }
        requireRetryable();
        if (attemptCount >= maxAttempts) {
            throw new IllegalNotificationStateException(
                    "Maximum attempts already reached for delivery " + id);
        }
        attemptCount++;
        lastError = error;
        updatedAt = now;
        status = attemptCount >= maxAttempts ? DeliveryStatus.UNDELIVERED : DeliveryStatus.RETRYING;
    }

    /**
     * Records a successful provider attempt and moves the delivery to terminal {@code DELIVERED}.
     */
    public void recordSuccess(Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        requireRetryable();
        attemptCount++;
        status = DeliveryStatus.DELIVERED;
        lastError = null;
        updatedAt = now;
        sentAt = now;
    }

    public boolean isFinal() {
        return status == DeliveryStatus.DELIVERED || status == DeliveryStatus.UNDELIVERED;
    }

    public boolean canAttempt(int maxAttempts) {
        return !isFinal() && attemptCount < maxAttempts;
    }

    private void requireRetryable() {
        if (isFinal()) {
            throw new IllegalNotificationStateException(
                    "Delivery " + id + " is already final (" + status + ")");
        }
    }

    public UUID id() {
        return id;
    }

    public UUID eventId() {
        return eventId;
    }

    public String eventType() {
        return eventType;
    }

    public String correlationId() {
        return correlationId;
    }

    public UUID customerId() {
        return customerId;
    }

    public String recipient() {
        return recipient;
    }

    public NotificationChannel channel() {
        return channel;
    }

    public String templateCode() {
        return templateCode;
    }

    public String body() {
        return body;
    }

    public DeliveryStatus status() {
        return status;
    }

    public int attemptCount() {
        return attemptCount;
    }

    public String lastError() {
        return lastError;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Instant sentAt() {
        return sentAt;
    }
}
