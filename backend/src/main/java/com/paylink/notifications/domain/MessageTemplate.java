package com.paylink.notifications.domain;

import com.paylink.notifications.NotificationChannel;
import java.util.Objects;

/** Active message template for a template code and delivery channel. */
public record MessageTemplate(String code, NotificationChannel channel, String bodyTemplate) {

    public MessageTemplate {
        Objects.requireNonNull(code, "code must not be null");
        Objects.requireNonNull(channel, "channel must not be null");
        Objects.requireNonNull(bodyTemplate, "bodyTemplate must not be null");
    }
}
