package com.paylink.notifications.application;

import java.util.Set;
import org.springframework.boot.autoconfigure.AutoConfigurationImportFilter;
import org.springframework.boot.autoconfigure.AutoConfigurationMetadata;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;

/**
 * Excludes Spring Boot's RabbitMQ auto-configurations when {@code
 * paylink.notifications.broker.enabled} is {@code false} (the default for local runs and CI tests
 * without a RabbitMQ broker).
 */
public class NotificationBrokerAutoConfigurationFilter
        implements AutoConfigurationImportFilter, EnvironmentAware {

    private static final String BROKER_ENABLED_PROPERTY = "paylink.notifications.broker.enabled";

    private static final Set<String> RABBIT_AUTO_CONFIGURATIONS =
            Set.of(
                    "org.springframework.boot.amqp.rabbitmq.autoconfigure.AmqpRabbitAutoConfiguration",
                    "org.springframework.boot.amqp.rabbitmq.autoconfigure.health.AmqpRabbitHealthContributorAutoConfiguration");

    private Environment environment;

    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    @Override
    public boolean[] match(
            String[] autoConfigurationClasses,
            AutoConfigurationMetadata autoConfigurationMetadata) {
        boolean brokerEnabled =
                environment != null
                        && Boolean.TRUE.equals(
                                environment.getProperty(
                                        BROKER_ENABLED_PROPERTY, Boolean.class, Boolean.FALSE));
        boolean[] matches = new boolean[autoConfigurationClasses.length];
        for (int i = 0; i < autoConfigurationClasses.length; i++) {
            String candidate = autoConfigurationClasses[i];
            matches[i] =
                    brokerEnabled
                            || candidate == null
                            || !RABBIT_AUTO_CONFIGURATIONS.contains(candidate);
        }
        return matches;
    }
}
