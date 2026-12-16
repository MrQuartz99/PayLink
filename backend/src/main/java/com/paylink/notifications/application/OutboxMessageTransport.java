package com.paylink.notifications.application;

import com.paylink.notifications.domain.NotificationMessage;

/**
 * Transport used by the outbox relay to hand a message to the notification consumer. RabbitMQ is
 * used when the broker is enabled; otherwise the same consumer runs in-process.
 */
public interface OutboxMessageTransport {

    void dispatch(NotificationMessage message);
}
