package com.paylink.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.domain.NotificationMessage;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class NotificationMessageCodecTest {

    private final NotificationMessageCodec codec =
            new NotificationMessageCodec(JsonMapper.builder().build());

    @Test
    void roundTripsNotificationMessageAsJson() {
        NotificationMessage message =
                new NotificationMessage(
                        UUID.fromString("11111111-1111-4111-8111-111111111111"),
                        "PAYMENT_COMPLETED",
                        "PAYMENT_COMPLETED",
                        null,
                        "PAY-42",
                        UUID.fromString("22222222-2222-4222-8222-222222222222"),
                        null,
                        "PAY-42",
                        "ELECTROCO",
                        Map.of("reference", "PAY-42", "total", "352.50"),
                        "2026-12-16T10:00:00Z");

        String json = codec.encode(message);
        NotificationMessage decoded = codec.decode(json);

        assertThat(json).contains("\"eventType\":\"PAYMENT_COMPLETED\"");
        assertThat(decoded).isEqualTo(message);
        assertThat(decoded.variables()).containsEntry("total", "352.50");
    }

    @Test
    void roundTripsExplicitChannelAndRecipient() {
        NotificationMessage message =
                new NotificationMessage(
                        UUID.randomUUID(),
                        "NOTIFICATION_REQUESTED",
                        "TOP_UP_COMPLETED",
                        NotificationChannel.PUSH,
                        "TOP-1",
                        UUID.randomUUID(),
                        "device-token-1",
                        null,
                        null,
                        Map.of("reference", "TOP-1", "amount", "100.00"),
                        "2026-12-16T10:00:00Z");

        assertThat(codec.decode(codec.encode(message))).isEqualTo(message);
    }

    @Test
    void malformedJsonRaisesSerializationException() {
        assertThatThrownBy(() -> codec.decode("{not-json"))
                .isInstanceOf(NotificationSerializationException.class)
                .hasMessageContaining("decode");
    }
}
