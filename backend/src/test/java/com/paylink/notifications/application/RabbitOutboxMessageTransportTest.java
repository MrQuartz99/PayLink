package com.paylink.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.paylink.notifications.NotificationTestSupport;
import com.paylink.notifications.domain.NotificationMessage;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbitmq.client.RabbitAmqpTemplate;
import tools.jackson.databind.json.JsonMapper;

class RabbitOutboxMessageTransportTest {

    private static final String EXCHANGE = "paylink.notifications.exchange";
    private static final String ROUTING_KEY = "notification.requested";

    private RabbitAmqpTemplate template;
    private NotificationMessageCodec codec;
    private NotificationsProperties properties;
    private RabbitOutboxMessageTransport transport;

    @BeforeEach
    void setUp() {
        template = mock(RabbitAmqpTemplate.class);
        codec = new NotificationMessageCodec(JsonMapper.builder().build());
        properties = NotificationTestSupport.properties(true);
        transport = new RabbitOutboxMessageTransport(template, codec, properties);
    }

    private static NotificationMessage message() {
        return new NotificationMessage(
                UUID.fromString("66666666-0000-4000-8000-000000000001"),
                "PAYMENT_COMPLETED",
                "PAYMENT_COMPLETED",
                null,
                "PAY-100",
                UUID.fromString("33333333-0000-4000-8000-000000000001"),
                null,
                "PAY-100",
                "ELECTROCO",
                Map.of("reference", "PAY-100"),
                "2026-12-16T10:00:00Z");
    }

    @Test
    void publishesDurableJsonMessageWithMetadataAndWaitsForConfirmation() {
        when(template.send(eq(EXCHANGE), eq(ROUTING_KEY), any(Message.class)))
                .thenReturn(CompletableFuture.completedFuture(true));

        transport.dispatch(message());

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(template).send(eq(EXCHANGE), eq(ROUTING_KEY), captor.capture());
        Message sent = captor.getValue();
        assertThat(new String(sent.getBody(), StandardCharsets.UTF_8))
                .isEqualTo(codec.encode(message()));
        MessageProperties properties = sent.getMessageProperties();
        assertThat(properties.getContentType()).isEqualTo(MessageProperties.CONTENT_TYPE_JSON);
        assertThat(properties.getContentEncoding()).isEqualTo(StandardCharsets.UTF_8.name());
        assertThat(properties.getMessageId()).isEqualTo("66666666-0000-4000-8000-000000000001");
        assertThat(properties.getCorrelationId()).isEqualTo("PAY-100");
        assertThat(properties.getDeliveryMode()).isEqualTo(MessageDeliveryMode.PERSISTENT);
    }

    @Test
    void unconfirmedPublishFailsSoOutboxStaysPending() {
        when(template.send(eq(EXCHANGE), eq(ROUTING_KEY), any(Message.class)))
                .thenReturn(CompletableFuture.completedFuture(false));

        assertThatThrownBy(() -> transport.dispatch(message()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("did not confirm");
    }

    @Test
    void failedFutureIsSurfacedAsRuntimeFailure() {
        when(template.send(eq(EXCHANGE), eq(ROUTING_KEY), any(Message.class)))
                .thenReturn(
                        CompletableFuture.failedFuture(
                                new IllegalStateException("broker connection refused")));

        assertThatThrownBy(() -> transport.dispatch(message()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RabbitMQ publish failed")
                .hasCauseInstanceOf(IllegalStateException.class);
    }
}
