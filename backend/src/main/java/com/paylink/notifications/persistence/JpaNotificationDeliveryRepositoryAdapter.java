package com.paylink.notifications.persistence;

import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.domain.NotificationDelivery;
import com.paylink.notifications.domain.NotificationDeliveryRepository;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

/** JPA adapter implementing {@link NotificationDeliveryRepository}. */
@Repository
public class JpaNotificationDeliveryRepositoryAdapter implements NotificationDeliveryRepository {

    private final NotificationDeliveryJpaRepository deliveryJpaRepository;

    public JpaNotificationDeliveryRepositoryAdapter(
            NotificationDeliveryJpaRepository deliveryJpaRepository) {
        this.deliveryJpaRepository = deliveryJpaRepository;
    }

    @Override
    public Optional<NotificationDelivery> findByEventIdAndChannel(
            UUID eventId, NotificationChannel channel) {
        return deliveryJpaRepository
                .findByEventIdAndChannel(eventId, channel)
                .map(JpaNotificationDeliveryRepositoryAdapter::toDomain);
    }

    @Override
    public Page<NotificationDelivery> findByCustomer(
            UUID customerId, NotificationChannel channel, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<NotificationDeliveryEntity> entities =
                channel == null
                        ? deliveryJpaRepository.findByCustomerIdOrderByCreatedAtDesc(
                                customerId, pageable)
                        : deliveryJpaRepository.findByCustomerIdAndChannelOrderByCreatedAtDesc(
                                customerId, channel, pageable);
        return entities.map(JpaNotificationDeliveryRepositoryAdapter::toDomain);
    }

    @Override
    public void save(NotificationDelivery delivery) {
        NotificationDeliveryEntity entity =
                deliveryJpaRepository
                        .findById(delivery.id())
                        .map(
                                existing -> {
                                    existing.update(
                                            delivery.status(),
                                            delivery.attemptCount(),
                                            delivery.lastError(),
                                            delivery.updatedAt(),
                                            delivery.sentAt());
                                    return existing;
                                })
                        .orElseGet(
                                () ->
                                        new NotificationDeliveryEntity(
                                                delivery.id(),
                                                delivery.eventId(),
                                                delivery.eventType(),
                                                delivery.correlationId(),
                                                delivery.customerId(),
                                                delivery.recipient(),
                                                delivery.channel(),
                                                delivery.templateCode(),
                                                delivery.body(),
                                                delivery.status(),
                                                delivery.attemptCount(),
                                                delivery.lastError(),
                                                delivery.createdAt(),
                                                delivery.updatedAt(),
                                                delivery.sentAt()));
        deliveryJpaRepository.save(entity);
    }

    private static NotificationDelivery toDomain(NotificationDeliveryEntity entity) {
        return NotificationDelivery.reconstitute(
                entity.getId(),
                entity.getEventId(),
                entity.getEventType(),
                entity.getCorrelationId(),
                entity.getCustomerId(),
                entity.getRecipient(),
                entity.getChannel(),
                entity.getTemplateCode(),
                entity.getBody(),
                entity.getStatus(),
                entity.getAttemptCount(),
                entity.getLastError(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getSentAt());
    }
}
