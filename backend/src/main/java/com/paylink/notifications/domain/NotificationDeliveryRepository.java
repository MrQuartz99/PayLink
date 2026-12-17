package com.paylink.notifications.domain;

import com.paylink.notifications.NotificationChannel;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;

/** Outbound port for durable per-channel notification delivery records. */
public interface NotificationDeliveryRepository {

    Optional<NotificationDelivery> findByEventIdAndChannel(
            UUID eventId, NotificationChannel channel);

    void save(NotificationDelivery delivery);

    /**
     * Newest-first page of one customer's delivery records. {@code channel} may be null for all
     * channels. Only the given customer's rows are ever returned.
     */
    Page<NotificationDelivery> findByCustomer(
            UUID customerId, NotificationChannel channel, int page, int size);
}
