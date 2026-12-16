package com.paylink.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.paylink.notifications.NotificationChannel;
import com.paylink.notifications.NotificationRequested;
import com.paylink.notifications.NotificationTemplateCodes;
import com.paylink.notifications.NotificationTestSupport;
import com.paylink.notifications.NotificationTestSupport.InMemoryOutboxRepository;
import com.paylink.notifications.NotificationTestSupport.MutableClock;
import com.paylink.notifications.domain.NotificationMessage;
import com.paylink.notifications.domain.NotificationOutboxEntry;
import com.paylink.payments.PaymentCompleted;
import com.paylink.payments.PaymentFailed;
import com.paylink.payments.PaymentRefunded;
import com.paylink.shared.Money;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class NotificationOutboxWriterTest {

    private static final Instant NOW = NotificationTestSupport.NOW;
    private static final UUID CUSTOMER_ID = UUID.fromString("33333333-0000-4000-8000-000000000001");

    private InMemoryOutboxRepository outboxRepository;
    private NotificationMessageCodec codec;
    private NotificationOutboxWriter writer;

    @BeforeEach
    void setUp() {
        outboxRepository = new InMemoryOutboxRepository();
        codec = new NotificationMessageCodec(JsonMapper.builder().build());
        writer = new NotificationOutboxWriter(outboxRepository, codec, new MutableClock(NOW));
    }

    @Test
    void capturesPaymentCompletedIntoOutboxWithDeterministicEventId() {
        PaymentCompleted event =
                new PaymentCompleted(
                        "PAY-100",
                        UUID.randomUUID(),
                        CUSTOMER_ID,
                        null,
                        "ELECTROCO",
                        Money.of("350.00"),
                        Money.of("2.50"),
                        Money.of("352.50"),
                        NOW);

        writer.on(event);
        writer.on(event);

        List<NotificationOutboxEntry> entries = outboxRepository.all();
        assertThat(entries).hasSize(1);
        NotificationOutboxEntry entry = entries.getFirst();
        assertThat(entry.eventType()).isEqualTo(NotificationTemplateCodes.PAYMENT_COMPLETED);
        assertThat(entry.reference()).isEqualTo("PAY-100");
        assertThat(entry.correlationId()).isEqualTo("PAY-100");
        assertThat(entry.status()).isEqualTo(com.paylink.notifications.domain.OutboxStatus.PENDING);
        assertThat(entry.createdAt()).isEqualTo(NOW);

        NotificationMessage message = codec.decode(entry.payload());
        assertThat(message.eventId()).isEqualTo(entry.eventId());
        assertThat(message.templateCode()).isEqualTo(NotificationTemplateCodes.PAYMENT_COMPLETED);
        assertThat(message.channel()).isNull();
        assertThat(message.customerId()).isEqualTo(CUSTOMER_ID);
        assertThat(message.billerCode()).isEqualTo("ELECTROCO");
        assertThat(message.variables())
                .containsEntry("reference", "PAY-100")
                .containsEntry("billerCode", "ELECTROCO")
                .containsEntry("billAmount", "350.00")
                .containsEntry("fee", "2.50")
                .containsEntry("total", "352.50");
    }

    @Test
    void paymentFailedAndPaymentRefundedForSameReferenceCollapseToFailedNotification() {
        PaymentFailed failed =
                new PaymentFailed(
                        "PAY-200",
                        UUID.randomUUID(),
                        CUSTOMER_ID,
                        null,
                        "AQUACO",
                        Money.of("200.00"),
                        Money.of("2.50"),
                        Money.of("202.50"),
                        "Amount exceeds bill",
                        NOW);
        PaymentRefunded refunded =
                new PaymentRefunded(
                        "PAY-200",
                        UUID.randomUUID(),
                        CUSTOMER_ID,
                        null,
                        "AQUACO",
                        Money.of("200.00"),
                        Money.of("2.50"),
                        Money.of("202.50"),
                        NOW.plusSeconds(1));

        writer.on(failed);
        writer.on(refunded);

        List<NotificationOutboxEntry> entries = outboxRepository.all();
        assertThat(entries).hasSize(1);
        assertThat(entries.getFirst().eventType())
                .isEqualTo(NotificationTemplateCodes.PAYMENT_FAILED);
        NotificationMessage message = codec.decode(entries.getFirst().payload());
        assertThat(message.variables())
                .containsEntry("reason", "Amount exceeds bill")
                .containsEntry("total", "202.50");
    }

    @Test
    void standalonePaymentRefundedProducesRefundCompletedNotification() {
        PaymentRefunded refunded =
                new PaymentRefunded(
                        "PAY-300",
                        UUID.randomUUID(),
                        CUSTOMER_ID,
                        null,
                        "ELECTROCO",
                        Money.of("100.00"),
                        Money.of("2.50"),
                        Money.of("102.50"),
                        NOW);

        writer.on(refunded);

        NotificationOutboxEntry entry = outboxRepository.all().getFirst();
        assertThat(entry.eventType()).isEqualTo(NotificationTemplateCodes.REFUND_COMPLETED);
        assertThat(codec.decode(entry.payload()).templateCode())
                .isEqualTo(NotificationTemplateCodes.REFUND_COMPLETED);
    }

    @Test
    void capturesExplicitNotificationRequestedWithExplicitChannelAndRecipient() {
        UUID eventId = UUID.randomUUID();
        NotificationRequested requested =
                new NotificationRequested(
                        eventId,
                        NotificationTemplateCodes.TOP_UP_COMPLETED,
                        NotificationChannel.PUSH,
                        CUSTOMER_ID,
                        "device-token-7",
                        Map.of("reference", "TOP-9", "amount", "100.00"),
                        "",
                        NOW);

        writer.on(requested);

        NotificationOutboxEntry entry = outboxRepository.all().getFirst();
        assertThat(entry.eventId()).isEqualTo(eventId);
        assertThat(entry.eventType()).isEqualTo("NOTIFICATION_REQUESTED");
        assertThat(entry.correlationId()).isEqualTo(eventId.toString());
        NotificationMessage message = codec.decode(entry.payload());
        assertThat(message.eventId()).isEqualTo(eventId);
        assertThat(message.templateCode()).isEqualTo(NotificationTemplateCodes.TOP_UP_COMPLETED);
        assertThat(message.channel()).isEqualTo(NotificationChannel.PUSH);
        assertThat(message.customerId()).isEqualTo(CUSTOMER_ID);
        assertThat(message.recipient()).isEqualTo("device-token-7");
        assertThat(message.variables()).containsEntry("amount", "100.00");
    }

    @Test
    void outboxStoreFailureIsSwallowedSoPaymentIsNeverAffected() {
        InMemoryOutboxRepository failing =
                new InMemoryOutboxRepository() {
                    @Override
                    public synchronized void save(NotificationOutboxEntry entry) {
                        throw new IllegalStateException("database unavailable");
                    }
                };
        NotificationOutboxWriter failingWriter =
                new NotificationOutboxWriter(failing, codec, new MutableClock(NOW));
        PaymentCompleted event =
                new PaymentCompleted(
                        "PAY-500",
                        UUID.randomUUID(),
                        CUSTOMER_ID,
                        null,
                        "ELECTROCO",
                        Money.of("10.00"),
                        Money.of("2.50"),
                        Money.of("12.50"),
                        NOW);

        assertThatCode(() -> failingWriter.on(event)).doesNotThrowAnyException();
    }
}
