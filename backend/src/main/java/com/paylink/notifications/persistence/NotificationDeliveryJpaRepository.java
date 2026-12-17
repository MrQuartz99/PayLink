package com.paylink.notifications.persistence;

import com.paylink.notifications.NotificationChannel;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link NotificationDeliveryEntity}. */
public interface NotificationDeliveryJpaRepository
        extends JpaRepository<NotificationDeliveryEntity, UUID> {

    Optional<NotificationDeliveryEntity> findByEventIdAndChannel(
            UUID eventId, NotificationChannel channel);

    Page<NotificationDeliveryEntity> findByCustomerIdOrderByCreatedAtDesc(
            UUID customerId, Pageable pageable);

    Page<NotificationDeliveryEntity> findByCustomerIdAndChannelOrderByCreatedAtDesc(
            UUID customerId, NotificationChannel channel, Pageable pageable);
}
