package com.paylink.notifications.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/** Durable outbox row written in the payment transaction and relayed asynchronously. */
public record NotificationOutboxEntry(
        UUID id,
        UUID eventId,
        String eventType,
        String reference,
        String correlationId,
        String payload,
        OutboxStatus status,
        int attemptCount,
        String lastError,
        Instant createdAt,
        Instant publishedAt,
        Instant updatedAt) {

    public NotificationOutboxEntry {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(eventId, "eventId must not be null");
        Objects.requireNonNull(eventType, "eventType must not be null");
        Objects.requireNonNull(correlationId, "correlationId must not be null");
        Objects.requireNonNull(payload, "payload must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");
        Objects.requireNonNull(updatedAt, "updatedAt must not be null");
    }

    public static NotificationOutboxEntry pending(
            UUID id,
            UUID eventId,
            String eventType,
            String reference,
            String correlationId,
            String payload,
            Instant createdAt) {
        return new NotificationOutboxEntry(
                id,
                eventId,
                eventType,
                reference,
                correlationId,
                payload,
                OutboxStatus.PENDING,
                0,
                null,
                createdAt,
                null,
                createdAt);
    }

    public boolean isPending() {
        return status == OutboxStatus.PENDING;
    }

    public NotificationOutboxEntry markPublished(Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        if (status == OutboxStatus.PUBLISHED) {
            return this;
        }
        return new NotificationOutboxEntry(
                id,
                eventId,
                eventType,
                reference,
                correlationId,
                payload,
                OutboxStatus.PUBLISHED,
                attemptCount,
                lastError,
                createdAt,
                now,
                now);
    }

    public NotificationOutboxEntry markPublishFailed(String error, Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        if (status == OutboxStatus.PUBLISHED) {
            throw new IllegalStateException("Cannot fail an already published outbox entry");
        }
        return new NotificationOutboxEntry(
                id,
                eventId,
                eventType,
                reference,
                correlationId,
                payload,
                OutboxStatus.PENDING,
                attemptCount + 1,
                error,
                createdAt,
                null,
                now);
    }

    public NotificationOutboxEntry markPermanentlyFailed(String error, Instant now) {
        Objects.requireNonNull(now, "now must not be null");
        if (status == OutboxStatus.PUBLISHED) {
            throw new IllegalStateException("Cannot fail an already published outbox entry");
        }
        return new NotificationOutboxEntry(
                id,
                eventId,
                eventType,
                reference,
                correlationId,
                payload,
                OutboxStatus.FAILED,
                attemptCount + 1,
                error,
                createdAt,
                null,
                now);
    }
}
