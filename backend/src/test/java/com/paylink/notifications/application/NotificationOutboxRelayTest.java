package com.paylink.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.paylink.notifications.NotificationTestSupport;
import com.paylink.notifications.NotificationTestSupport.InMemoryOutboxRepository;
import com.paylink.notifications.NotificationTestSupport.MutableClock;
import com.paylink.notifications.domain.NotificationMessage;
import com.paylink.notifications.domain.NotificationOutboxEntry;
import com.paylink.notifications.domain.OutboxStatus;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class NotificationOutboxRelayTest {

    private InMemoryOutboxRepository outboxRepository;
    private NotificationMessageCodec codec;
    private MutableClock clock;
    private NotificationsProperties properties;

    @BeforeEach
    void setUp() {
        outboxRepository = new InMemoryOutboxRepository();
        codec = new NotificationMessageCodec(JsonMapper.builder().build());
        clock = new MutableClock(NotificationTestSupport.NOW);
        properties = NotificationTestSupport.properties(false);
    }

    private NotificationOutboxEntry storePending(UUID eventId) {
        NotificationMessage message =
                new NotificationMessage(
                        eventId,
                        "PAYMENT_COMPLETED",
                        "PAYMENT_COMPLETED",
                        null,
                        "PAY-1",
                        UUID.randomUUID(),
                        null,
                        "PAY-1",
                        "ELECTROCO",
                        Map.of("reference", "PAY-1"),
                        "2026-12-16T10:00:00Z");
        NotificationOutboxEntry entry =
                NotificationOutboxEntry.pending(
                        UUID.randomUUID(),
                        eventId,
                        message.eventType(),
                        message.reference(),
                        message.correlationId(),
                        codec.encode(message),
                        clock.instant());
        outboxRepository.save(entry);
        return entry;
    }

    @Test
    void publishesPendingEntryAndMarksItPublished() {
        NotificationOutboxEntry entry = storePending(UUID.randomUUID());
        List<NotificationMessage> dispatched = new ArrayList<>();
        NotificationOutboxRelay relay =
                new NotificationOutboxRelay(
                        outboxRepository, codec, dispatched::add, properties, clock);

        int count = relay.relayPending();

        assertThat(count).isEqualTo(1);
        assertThat(dispatched).singleElement().isEqualTo(codec.decode(entry.payload()));
        NotificationOutboxEntry saved = outboxRepository.all().getFirst();
        assertThat(saved.status()).isEqualTo(OutboxStatus.PUBLISHED);
        assertThat(saved.publishedAt()).isEqualTo(clock.instant());
        assertThat(outboxRepository.findPending(20)).isEmpty();
    }

    @Test
    void failedPublishStaysPendingWithAttemptCountAndErrorThenRetries() {
        UUID eventId = UUID.randomUUID();
        storePending(eventId);
        boolean[] fail = {true};
        List<NotificationMessage> dispatched = new ArrayList<>();
        OutboxMessageTransport transport =
                message -> {
                    if (fail[0]) {
                        throw new IllegalStateException("broker unreachable");
                    }
                    dispatched.add(message);
                };
        NotificationOutboxRelay relay =
                new NotificationOutboxRelay(outboxRepository, codec, transport, properties, clock);

        assertThat(relay.relayPending()).isZero();

        NotificationOutboxEntry failed = outboxRepository.all().getFirst();
        assertThat(failed.status()).isEqualTo(OutboxStatus.PENDING);
        assertThat(failed.attemptCount()).isEqualTo(1);
        assertThat(failed.lastError()).contains("broker unreachable");
        assertThat(failed.publishedAt()).isNull();

        clock.advance(Duration.ofSeconds(2));
        fail[0] = false;
        assertThat(relay.relayPending()).isEqualTo(1);
        assertThat(dispatched).hasSize(1);
        NotificationOutboxEntry published = outboxRepository.all().getFirst();
        assertThat(published.status()).isEqualTo(OutboxStatus.PUBLISHED);
        assertThat(published.attemptCount()).isEqualTo(1);
        assertThat(published.publishedAt()).isEqualTo(clock.instant());
    }

    @Test
    void malformedPayloadIsMarkedFailedAndDoesNotBlockLaterEntries() {
        NotificationOutboxEntry broken =
                NotificationOutboxEntry.pending(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "PAYMENT_COMPLETED",
                        "PAY-1",
                        "PAY-1",
                        "{bad-json",
                        clock.instant());
        outboxRepository.save(broken);
        clock.advance(Duration.ofSeconds(1));
        storePending(UUID.randomUUID());
        List<NotificationMessage> dispatched = new ArrayList<>();
        NotificationOutboxRelay relay =
                new NotificationOutboxRelay(
                        outboxRepository, codec, dispatched::add, properties, clock);

        assertThat(relay.relayPending()).isEqualTo(1);

        assertThat(dispatched).hasSize(1);
        NotificationOutboxEntry savedBroken =
                outboxRepository.all().stream()
                        .filter(e -> e.id().equals(broken.id()))
                        .findFirst()
                        .orElseThrow();
        assertThat(savedBroken.status()).isEqualTo(OutboxStatus.FAILED);
        assertThat(savedBroken.attemptCount()).isEqualTo(1);
        assertThat(savedBroken.lastError()).contains("NotificationSerializationException");
        assertThat(outboxRepository.findPending(20)).isEmpty();
    }

    @Test
    void onlyRelaysConfiguredBatchSizePerPoll() {
        storePending(UUID.randomUUID());
        clock.advance(Duration.ofSeconds(1));
        storePending(UUID.randomUUID());
        NotificationsProperties batchSizeOne =
                new NotificationsProperties(
                        3,
                        Duration.ofSeconds(2),
                        1,
                        new NotificationsProperties.Broker(false, "ex", "q", "rk"),
                        50);
        List<NotificationMessage> dispatched = new ArrayList<>();
        NotificationOutboxRelay relay =
                new NotificationOutboxRelay(
                        outboxRepository, codec, dispatched::add, batchSizeOne, clock);

        assertThat(relay.relayPending()).isEqualTo(1);
        assertThat(outboxRepository.findPending(20)).hasSize(1);
        assertThat(relay.relayPending()).isEqualTo(1);
        assertThat(dispatched).hasSize(2);
    }
}
