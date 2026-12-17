package com.paylink.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurationImportFilter;
import org.springframework.core.io.support.SpringFactoriesLoader;
import org.springframework.mock.env.MockEnvironment;

class NotificationBrokerAutoConfigurationFilterTest {

    private static final String AMQP_RABBIT_AUTO_CONFIG =
            "org.springframework.boot.amqp.rabbitmq.autoconfigure.AmqpRabbitAutoConfiguration";
    private static final String AMQP_RABBIT_HEALTH_AUTO_CONFIG =
            "org.springframework.boot.amqp.rabbitmq.autoconfigure.health.AmqpRabbitHealthContributorAutoConfiguration";
    private static final String OTHER_AUTO_CONFIG =
            "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration";

    @Test
    void excludesRabbitAutoConfigurationsWhenBrokerDisabled() {
        NotificationBrokerAutoConfigurationFilter filter =
                new NotificationBrokerAutoConfigurationFilter();
        filter.setEnvironment(
                new MockEnvironment()
                        .withProperty("paylink.notifications.broker.enabled", "false"));

        boolean[] matches =
                filter.match(
                        new String[] {
                            AMQP_RABBIT_AUTO_CONFIG,
                            AMQP_RABBIT_HEALTH_AUTO_CONFIG,
                            OTHER_AUTO_CONFIG,
                            null
                        },
                        null);

        assertThat(matches).containsExactly(false, false, true, true);
    }

    @Test
    void includesRabbitAutoConfigurationsWhenBrokerEnabled() {
        NotificationBrokerAutoConfigurationFilter filter =
                new NotificationBrokerAutoConfigurationFilter();
        filter.setEnvironment(
                new MockEnvironment().withProperty("paylink.notifications.broker.enabled", "true"));

        boolean[] matches =
                filter.match(
                        new String[] {
                            AMQP_RABBIT_AUTO_CONFIG,
                            AMQP_RABBIT_HEALTH_AUTO_CONFIG,
                            OTHER_AUTO_CONFIG
                        },
                        null);

        assertThat(matches).containsExactly(true, true, true);
    }

    @Test
    void registeredInSpringFactories() {
        List<AutoConfigurationImportFilter> filters =
                SpringFactoriesLoader.loadFactories(
                        AutoConfigurationImportFilter.class, getClass().getClassLoader());

        assertThat(filters)
                .anySatisfy(
                        filter ->
                                assertThat(filter)
                                        .isInstanceOf(
                                                NotificationBrokerAutoConfigurationFilter.class));
    }
}
