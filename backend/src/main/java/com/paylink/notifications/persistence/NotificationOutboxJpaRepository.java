package com.paylink.notifications.persistence;

import com.paylink.notifications.domain.OutboxStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link NotificationOutboxEntity}. */
public interface NotificationOutboxJpaRepository
        extends JpaRepository<NotificationOutboxEntity, UUID> {

    List<NotificationOutboxEntity> findByStatusOrderByCreatedAtAsc(
            OutboxStatus status, Pageable pageable);

    boolean existsByEventId(UUID eventId);

    boolean existsByReferenceAndEventType(String reference, String eventType);
}
