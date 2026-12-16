package com.paylink.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.domain.NotificationMessage;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import tools.jackson.databind.json.JsonMapper;

class RabbitNotificationListenerTest {

    private final NotificationMessageCodec codec =
            new NotificationMessageCodec(JsonMapper.builder().build());

    @Test
    void decodesJsonPayloadAndDelegatesToDispatcher() {
        NotificationDispatcher dispatcher = mock(NotificationDispatcher.class);
        RabbitNotificationListener listener = new RabbitNotificationListener(codec, dispatcher);
        NotificationMessage message =
                new NotificationMessage(
                        UUID.fromString("77777777-0000-4000-8000-000000000001"),
                        "PAYMENT_COMPLETED",
                        "PAYMENT_COMPLETED",
                        NotificationChannel.SMS,
                        "PAY-100",
                        UUID.randomUUID(),
                        null,
                        "PAY-100",
                        "ELECTROCO",
                        Map.of("reference", "PAY-100"),
                        "2026-12-16T10:00:00Z");
        Message amqpMessage =
                new Message(
                        codec.encode(message).getBytes(StandardCharsets.UTF_8),
                        new MessageProperties());

        listener.onMessage(amqpMessage);

        verify(dispatcher).handle(message);
    }

    @Test
    void listensToConfiguredQueueProperty() throws NoSuchMethodException {
        Method method = RabbitNotificationListener.class.getMethod("onMessage", Message.class);
        RabbitListener annotation = method.getAnnotation(RabbitListener.class);

        assertThat(annotation).isNotNull();
        assertThat(annotation.queues())
                .containsExactly(
                        "${paylink.notifications.broker.queue:paylink.notifications.queue}");
    }
}
