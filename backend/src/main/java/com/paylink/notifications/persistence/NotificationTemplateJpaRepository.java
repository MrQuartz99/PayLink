package com.paylink.notifications.persistence;

import com.paylink.notifications.NotificationChannel;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data JPA repository for {@link NotificationTemplateEntity}. */
public interface NotificationTemplateJpaRepository
        extends JpaRepository<NotificationTemplateEntity, UUID> {

    Optional<NotificationTemplateEntity> findByCodeAndChannelAndActiveTrue(
            String code, NotificationChannel channel);
}
