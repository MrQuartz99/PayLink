package com.paylink.notifications.application;

import com.paylink.notifications.domain.NotificationMessage;
import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Fallback transport when RabbitMQ is disabled (default for tests and IDE runs). It runs the same
 * dispatcher path as the broker listener so retries and delivery records behave identically.
 */
@Component
@ConditionalOnProperty(
        name = "paylink.notifications.broker.enabled",
        havingValue = "false",
        matchIfMissing = true)
public class DirectOutboxMessageTransport implements OutboxMessageTransport {

    private final NotificationDispatcher dispatcher;

    public DirectOutboxMessageTransport(NotificationDispatcher dispatcher) {
        this.dispatcher = Objects.requireNonNull(dispatcher, "dispatcher must not be null");
    }

    @Override
    public void dispatch(NotificationMessage message) {
        dispatcher.handle(message);
    }
}
