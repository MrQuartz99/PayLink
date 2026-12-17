package com.paylink.notifications.application;

import com.paylink.notifications.domain.NotificationMessage;
import java.util.Objects;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/** JSON codec for {@link NotificationMessage} used by the outbox and RabbitMQ adapter. */
@Component
public class NotificationMessageCodec {

    private final ObjectMapper objectMapper;

    public NotificationMessageCodec(ObjectMapper objectMapper) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
    }

    public String encode(NotificationMessage message) {
        Objects.requireNonNull(message, "message must not be null");
        try {
            return objectMapper.writeValueAsString(message);
        } catch (Exception ex) {
            throw new NotificationSerializationException(
                    "Failed to encode notification message for event " + message.eventId(), ex);
        }
    }

    public NotificationMessage decode(String payload) {
        Objects.requireNonNull(payload, "payload must not be null");
        try {
            return objectMapper.readValue(payload, NotificationMessage.class);
        } catch (Exception ex) {
            throw new NotificationSerializationException(
                    "Failed to decode notification message payload", ex);
        }
    }
}
