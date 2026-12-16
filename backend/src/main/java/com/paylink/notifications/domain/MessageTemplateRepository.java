package com.paylink.notifications.domain;

import com.paylink.notifications.NotificationChannel;
import java.util.Optional;

/** Outbound port for loading active notification templates. */
public interface MessageTemplateRepository {

    Optional<MessageTemplate> findActive(String code, NotificationChannel channel);
}
