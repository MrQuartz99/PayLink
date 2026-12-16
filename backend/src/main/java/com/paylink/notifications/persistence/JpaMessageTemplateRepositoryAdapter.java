package com.paylink.notifications.persistence;

import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.domain.MessageTemplate;
import com.paylink.notifications.domain.MessageTemplateRepository;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** JPA adapter implementing {@link MessageTemplateRepository}. */
@Repository
public class JpaMessageTemplateRepositoryAdapter implements MessageTemplateRepository {

    private final NotificationTemplateJpaRepository templateJpaRepository;

    public JpaMessageTemplateRepositoryAdapter(
            NotificationTemplateJpaRepository templateJpaRepository) {
        this.templateJpaRepository = templateJpaRepository;
    }

    @Override
    public Optional<MessageTemplate> findActive(String code, NotificationChannel channel) {
        return templateJpaRepository
                .findByCodeAndChannelAndActiveTrue(code, channel)
                .map(
                        entity ->
                                new MessageTemplate(
                                        entity.getCode(),
                                        entity.getChannel(),
                                        entity.getBodyTemplate()));
    }
}
