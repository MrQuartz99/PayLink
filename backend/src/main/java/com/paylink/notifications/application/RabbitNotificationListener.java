package com.paylink.notifications.application;

import com.paylink.notifications.domain.NotificationMessage;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Consumes JSON notification messages from the RabbitMQ queue and dispatches them. */
@Component
@ConditionalOnProperty(name = "paylink.notifications.broker.enabled", havingValue = "true")
public class RabbitNotificationListener {

    private static final Logger log = LoggerFactory.getLogger(RabbitNotificationListener.class);

    private final NotificationMessageCodec codec;
    private final NotificationDispatcher dispatcher;

    public RabbitNotificationListener(
            NotificationMessageCodec codec, NotificationDispatcher dispatcher) {
        this.codec = Objects.requireNonNull(codec, "codec must not be null");
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher must not be null");
    }

    @RabbitListener(queues = "${paylink.notifications.broker.queue:paylink.notifications.queue}")
    public void onMessage(Message message) {
        String payload = new String(message.getBody(), StandardCharsets.UTF_8);
        NotificationMessage decoded = codec.decode(payload);
        log.debug(
                "Consumed notification event {} (type {}) from RabbitMQ",
                decoded.eventId(),
                decoded.eventType());
        dispatcher.handle(decoded);
    }
}
