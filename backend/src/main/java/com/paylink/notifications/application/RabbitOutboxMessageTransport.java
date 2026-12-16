package com.paylink.notifications.application;

import com.paylink.notifications.domain.NotificationMessage;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbitmq.client.RabbitAmqpTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Publishes notification messages as JSON to the configured RabbitMQ exchange. */
@Component
@ConditionalOnProperty(name = "paylink.notifications.broker.enabled", havingValue = "true")
public class RabbitOutboxMessageTransport implements OutboxMessageTransport {

    private final RabbitAmqpTemplate rabbitTemplate;
    private final NotificationMessageCodec codec;
    private final NotificationsProperties properties;

    public RabbitOutboxMessageTransport(
            RabbitAmqpTemplate rabbitTemplate,
            NotificationMessageCodec codec,
            NotificationsProperties properties) {
        this.rabbitTemplate =
                Objects.requireNonNull(rabbitTemplate, "rabbitTemplate must not be null");
        this.codec = Objects.requireNonNull(codec, "codec must not be null");
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
    }

    @Override
    public void dispatch(NotificationMessage message) {
        byte[] body = codec.encode(message).getBytes(StandardCharsets.UTF_8);
        MessageProperties messageProperties = new MessageProperties();
        messageProperties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        messageProperties.setContentEncoding(StandardCharsets.UTF_8.name());
        messageProperties.setMessageId(message.eventId().toString());
        messageProperties.setCorrelationId(message.correlationId());
        messageProperties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        Boolean confirmed;
        try {
            confirmed =
                    rabbitTemplate
                            .send(
                                    properties.broker().exchange(),
                                    properties.broker().routingKey(),
                                    new Message(body, messageProperties))
                            .join();
        } catch (CompletionException | CancellationException ex) {
            Throwable cause = ex.getCause() == null ? ex : ex.getCause();
            throw new IllegalStateException(
                    "RabbitMQ publish failed for event " + message.eventId(), cause);
        }
        if (!Boolean.TRUE.equals(confirmed)) {
            throw new IllegalStateException(
                    "RabbitMQ did not confirm publish for event " + message.eventId());
        }
    }
}
