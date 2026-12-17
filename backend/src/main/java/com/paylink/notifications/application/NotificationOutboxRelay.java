package com.paylink.notifications.application;

import com.paylink.notifications.domain.NotificationMessage;
import com.paylink.notifications.domain.NotificationOutboxEntry;
import com.paylink.notifications.domain.NotificationOutboxRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled relay that reads {@code PENDING} outbox rows and publishes them through the configured
 * transport (RabbitMQ when enabled, direct dispatch otherwise). Failed publishes stay pending and
 * are retried on the next poll (FR-22, NFR-3).
 */
@Component
public class NotificationOutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxRelay.class);

    private final NotificationOutboxRepository outboxRepository;
    private final NotificationMessageCodec codec;
    private final OutboxMessageTransport transport;
    private final NotificationsProperties properties;
    private final Clock clock;

    public NotificationOutboxRelay(
            NotificationOutboxRepository outboxRepository,
            NotificationMessageCodec codec,
            OutboxMessageTransport transport,
            NotificationsProperties properties,
            Clock clock) {
        this.outboxRepository = outboxRepository;
        this.codec = codec;
        this.transport = transport;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${paylink.notifications.outbox-poll-interval:PT2S}")
    public void pollOutbox() {
        relayPending();
    }

    /**
     * Relays at most one configured batch of pending outbox rows and returns how many succeeded.
     */
    public int relayPending() {
        List<NotificationOutboxEntry> pending =
                outboxRepository.findPending(properties.outboxBatchSize());
        int relayed = 0;
        for (NotificationOutboxEntry entry : pending) {
            if (!entry.isPending()) {
                continue;
            }
            Instant now = clock.instant();
            try {
                NotificationMessage message = codec.decode(entry.payload());
                transport.dispatch(message);
                outboxRepository.save(entry.markPublished(now));
                relayed++;
            } catch (NotificationSerializationException ex) {
                String error = describe(ex);
                log.error(
                        "Malformed notification outbox payload on entry {} for event {}; marking"
                                + " FAILED: {}",
                        entry.id(),
                        entry.eventId(),
                        error);
                try {
                    outboxRepository.save(entry.markPermanentlyFailed(error, now));
                } catch (RuntimeException saveEx) {
                    log.error(
                            "Failed to mark malformed outbox entry {} as FAILED",
                            entry.id(),
                            saveEx);
                }
            } catch (RuntimeException ex) {
                String error = describe(ex);
                log.warn(
                        "Failed to publish notification outbox entry {} for event {}; will retry:"
                                + " {}",
                        entry.id(),
                        entry.eventId(),
                        error);
                try {
                    outboxRepository.save(entry.markPublishFailed(error, now));
                } catch (RuntimeException saveEx) {
                    log.error(
                            "Failed to record outbox publish failure for entry {}",
                            entry.id(),
                            saveEx);
                }
            }
        }
        return relayed;
    }

    private static String describe(RuntimeException ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        String description = ex.getClass().getSimpleName() + ": " + message;
        return description.length() <= 1000 ? description : description.substring(0, 1000);
    }
}
