package com.paylink.notifications.domain;

import java.util.List;
import java.util.UUID;

/** Outbound port for the notifications transactional outbox. */
public interface NotificationOutboxRepository {

    boolean existsByEventId(UUID eventId);

    boolean existsByReferenceAndEventType(String reference, String eventType);

    void save(NotificationOutboxEntry entry);

    List<NotificationOutboxEntry> findPending(int limit);
}
