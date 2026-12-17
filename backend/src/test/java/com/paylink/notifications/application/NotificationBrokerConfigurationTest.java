package com.paylink.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.notifications.NotificationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;

class NotificationBrokerConfigurationTest {

    @Test
    void declaresDurableDirectExchangeQueueAndBindingFromConfiguration() {
        NotificationBrokerConfiguration configuration = new NotificationBrokerConfiguration();
        NotificationsProperties properties = NotificationTestSupport.properties(true);

        DirectExchange exchange = configuration.notificationExchange(properties);
        Queue queue = configuration.notificationQueue(properties);
        Binding binding = configuration.notificationBinding(queue, exchange, properties);

        assertThat(exchange.getName()).isEqualTo("paylink.notifications.exchange");
        assertThat(exchange.isDurable()).isTrue();
        assertThat(exchange.getType()).isEqualTo("direct");
        assertThat(queue.getName()).isEqualTo("paylink.notifications.queue");
        assertThat(queue.isDurable()).isTrue();
        assertThat(binding.getExchange()).isEqualTo("paylink.notifications.exchange");
        assertThat(binding.getDestination()).isEqualTo("paylink.notifications.queue");
        assertThat(binding.getDestinationType()).isEqualTo(Binding.DestinationType.QUEUE);
        assertThat(binding.getRoutingKey()).isEqualTo("notification.requested");
    }
}
