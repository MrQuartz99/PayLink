package com.paylink.notifications.domain;

import com.paylink.notifications.NotificationChannel;
import java.util.Optional;
import java.util.UUID;

/** Outbound port for durable per-channel notification delivery records. */
public interface NotificationDeliveryRepository {

    Optional<NotificationDelivery> findByEventIdAndChannel(
            UUID eventId, NotificationChannel channel);

    void save(NotificationDelivery delivery);
}
