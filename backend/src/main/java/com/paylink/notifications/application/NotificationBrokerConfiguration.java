package com.paylink.notifications.application;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Declares the durable RabbitMQ exchange, queue and binding for notifications (FR-22). */
@Configuration
@ConditionalOnProperty(name = "paylink.notifications.broker.enabled", havingValue = "true")
public class NotificationBrokerConfiguration {

    @Bean
    public DirectExchange notificationExchange(NotificationsProperties properties) {
        return ExchangeBuilder.directExchange(properties.broker().exchange()).durable(true).build();
    }

    @Bean
    public Queue notificationQueue(NotificationsProperties properties) {
        return QueueBuilder.durable(properties.broker().queue()).build();
    }

    @Bean
    public Binding notificationBinding(
            Queue notificationQueue,
            DirectExchange notificationExchange,
            NotificationsProperties properties) {
        return BindingBuilder.bind(notificationQueue)
                .to(notificationExchange)
                .with(properties.broker().routingKey());
    }
}
