package com.paylink.notifications.persistence;

import com.paylink.notifications.DeliveryStatus;
import com.paylink.notifications.NotificationChannel;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Persistence entity for {@code notifications.notification_delivery}. */
@Entity
@Table(schema = "notifications", name = "notification_delivery")
public class NotificationDeliveryEntity {

    @Id
    @Column(name = "id", nullable = false)
    private UUID id;

    @Column(name = "event_id", nullable = false)
    private UUID eventId;

    @Column(name = "event_type", nullable = false, length = 40)
    private String eventType;

    @Column(name = "correlation_id", nullable = false, length = 80)
    private String correlationId;

    @Column(name = "customer_id", nullable = false)
    private UUID customerId;

    @Column(name = "recipient", nullable = false, length = 120)
    private String recipient;

    @Enumerated(EnumType.STRING)
    @Column(name = "channel", nullable = false, length = 10)
    private NotificationChannel channel;

    @Column(name = "template_code", nullable = false, length = 40)
    private String templateCode;

    @Column(name = "body", nullable = false, columnDefinition = "TEXT")
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 15)
    private DeliveryStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "last_error", columnDefinition = "TEXT")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected NotificationDeliveryEntity() {}

    public NotificationDeliveryEntity(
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
        this.id = id;
        this.eventId = eventId;
        this.eventType = eventType;
        this.correlationId = correlationId;
        this.customerId = customerId;
        this.recipient = recipient;
        this.channel = channel;
        this.templateCode = templateCode;
        this.body = body;
        this.status = status;
        this.attemptCount = attemptCount;
        this.lastError = lastError;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.sentAt = sentAt;
    }

    public void update(
            DeliveryStatus status,
            int attemptCount,
            String lastError,
            Instant updatedAt,
            Instant sentAt) {
        this.status = status;
        this.attemptCount = attemptCount;
        this.lastError = lastError;
        this.updatedAt = updatedAt;
        this.sentAt = sentAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getEventId() {
        return eventId;
    }

    public String getEventType() {
        return eventType;
    }

    public String getCorrelationId() {
        return correlationId;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public String getRecipient() {
        return recipient;
    }

    public NotificationChannel getChannel() {
        return channel;
    }

    public String getTemplateCode() {
        return templateCode;
    }

    public String getBody() {
        return body;
    }

    public DeliveryStatus getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getSentAt() {
        return sentAt;
    }
}
