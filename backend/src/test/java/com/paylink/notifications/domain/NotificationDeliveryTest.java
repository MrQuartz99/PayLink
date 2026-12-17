package com.paylink.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.paylink.notifications.DeliveryStatus;
import com.paylink.notifications.NotificationChannel;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class NotificationDeliveryTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    private static NotificationDelivery pending() {
        return NotificationDelivery.pending(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "PAYMENT_COMPLETED",
                "PAY-1",
                UUID.randomUUID(),
                "01012345678",
                NotificationChannel.SMS,
                "PAYMENT_COMPLETED",
                "Payment paid",
                NOW);
    }

    @Test
    void failureMovesToRetryingThenUndeliveredAtMaxAttempts() {
        NotificationDelivery delivery = pending();

        assertThat(delivery.status()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(delivery.attemptCount()).isZero();
        assertThat(delivery.canAttempt(3)).isTrue();

        delivery.recordAttemptFailure("SmsProviderDownException: timeout", 3, NOW.plusSeconds(1));
        assertThat(delivery.status()).isEqualTo(DeliveryStatus.RETRYING);
        assertThat(delivery.attemptCount()).isEqualTo(1);
        assertThat(delivery.lastError()).contains("SmsProviderDownException");
        assertThat(delivery.canAttempt(3)).isTrue();

        delivery.recordAttemptFailure("SmsProviderDownException: timeout", 3, NOW.plusSeconds(2));
        assertThat(delivery.status()).isEqualTo(DeliveryStatus.RETRYING);
        assertThat(delivery.attemptCount()).isEqualTo(2);
        assertThat(delivery.canAttempt(3)).isTrue();

        delivery.recordAttemptFailure("SmsProviderDownException: timeout", 3, NOW.plusSeconds(3));
        assertThat(delivery.status()).isEqualTo(DeliveryStatus.UNDELIVERED);
        assertThat(delivery.attemptCount()).isEqualTo(3);
        assertThat(delivery.isFinal()).isTrue();
        assertThat(delivery.canAttempt(3)).isFalse();
        assertThat(delivery.lastError()).contains("timeout");
    }

    @Test
    void successAfterEarlierFailureMarksDeliveredAndCancelsFurtherAttempts() {
        NotificationDelivery delivery = pending();
        delivery.recordAttemptFailure("provider down", 3, NOW.plusSeconds(1));

        delivery.recordSuccess(NOW.plusSeconds(2));

        assertThat(delivery.status()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(delivery.attemptCount()).isEqualTo(2);
        assertThat(delivery.lastError()).isNull();
        assertThat(delivery.sentAt()).isEqualTo(NOW.plusSeconds(2));
        assertThat(delivery.canAttempt(3)).isFalse();
        assertThatThrownBy(() -> delivery.recordSuccess(NOW.plusSeconds(3)))
                .isInstanceOf(IllegalNotificationStateException.class);
    }

    @Test
    void rejectsFurtherFailuresOnceUndeliveredAndInvalidInputs() {
        NotificationDelivery delivery = pending();
        delivery.recordAttemptFailure("down", 1, NOW);
        assertThat(delivery.status()).isEqualTo(DeliveryStatus.UNDELIVERED);

        assertThatThrownBy(() -> delivery.recordAttemptFailure("again", 1, NOW))
                .isInstanceOf(IllegalNotificationStateException.class);
        assertThatThrownBy(() -> delivery.recordAttemptFailure("down", 0, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
