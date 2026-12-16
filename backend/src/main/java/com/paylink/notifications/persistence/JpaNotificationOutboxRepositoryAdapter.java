package com.paylink.notifications.persistence;

import com.paylink.notifications.domain.NotificationOutboxEntry;
import com.paylink.notifications.domain.NotificationOutboxRepository;
import com.paylink.notifications.domain.OutboxStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** JPA adapter implementing {@link NotificationOutboxRepository}. */
@Repository
public class JpaNotificationOutboxRepositoryAdapter implements NotificationOutboxRepository {

    private final NotificationOutboxJpaRepository outboxJpaRepository;

    public JpaNotificationOutboxRepositoryAdapter(
            NotificationOutboxJpaRepository outboxJpaRepository) {
        this.outboxJpaRepository = outboxJpaRepository;
    }

    @Override
    public boolean existsByEventId(UUID eventId) {
        return outboxJpaRepository.existsByEventId(eventId);
    }

    @Override
    public boolean existsByReferenceAndEventType(String reference, String eventType) {
        if (reference == null || reference.isBlank()) {
            return false;
        }
        return outboxJpaRepository.existsByReferenceAndEventType(reference, eventType);
    }

    @Override
    public void save(NotificationOutboxEntry entry) {
        NotificationOutboxEntity entity =
                outboxJpaRepository
                        .findById(entry.id())
                        .map(
                                existing -> {
                                    existing.update(
                                            entry.status(),
                                            entry.attemptCount(),
                                            entry.lastError(),
                                            entry.publishedAt(),
                                            entry.updatedAt());
                                    return existing;
                                })
                        .orElseGet(
                                () ->
                                        new NotificationOutboxEntity(
                                                entry.id(),
                                                entry.eventId(),
                                                entry.eventType(),
                                                entry.reference(),
                                                entry.correlationId(),
                                                entry.payload(),
                                                entry.status(),
                                                entry.attemptCount(),
                                                entry.lastError(),
                                                entry.createdAt(),
                                                entry.publishedAt(),
                                                entry.updatedAt()));
        outboxJpaRepository.save(entity);
    }

    @Override
    public List<NotificationOutboxEntry> findPending(int limit) {
        return outboxJpaRepository
                .findByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING, PageRequest.of(0, limit))
                .stream()
                .map(
                        entity ->
                                new NotificationOutboxEntry(
                                        entity.getId(),
                                        entity.getEventId(),
                                        entity.getEventType(),
                                        entity.getReference(),
                                        entity.getCorrelationId(),
                                        entity.getPayload(),
                                        entity.getStatus(),
                                        entity.getAttemptCount(),
                                        entity.getLastError(),
                                        entity.getCreatedAt(),
                                        entity.getPublishedAt(),
                                        entity.getUpdatedAt()))
                .toList();
    }
}
