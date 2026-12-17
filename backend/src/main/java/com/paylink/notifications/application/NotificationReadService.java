package com.paylink.notifications.application;

import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.domain.NotificationDelivery;
import com.paylink.notifications.domain.NotificationDeliveryRepository;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read side of the customer notification inbox (FR-22, FR-23): the signed-in customer's own SMS and
 * push delivery records, newest first. Page size is clamped to the configured maximum.
 */
@Service
public class NotificationReadService {

    private final NotificationDeliveryRepository deliveryRepository;
    private final NotificationsProperties properties;

    public NotificationReadService(
            NotificationDeliveryRepository deliveryRepository, NotificationsProperties properties) {
        this.deliveryRepository = deliveryRepository;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public Page<NotificationDelivery> listForCustomer(
            UUID customerId, NotificationChannel channel, int page, int requestedSize) {
        int size = Math.min(requestedSize, properties.inboxMaxPageSize());
        return deliveryRepository.findByCustomer(customerId, channel, page, size);
    }
}
