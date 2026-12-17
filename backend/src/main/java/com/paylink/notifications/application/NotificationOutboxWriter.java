package com.paylink.notifications.application;

import com.paylink.notifications.NotificationRequested;
import com.paylink.notifications.NotificationTemplateCodes;
import com.paylink.notifications.domain.NotificationMessage;
import com.paylink.notifications.domain.NotificationOutboxEntry;
import com.paylink.notifications.domain.NotificationOutboxRepository;
import com.paylink.payments.PaymentCompleted;
import com.paylink.payments.PaymentFailed;
import com.paylink.payments.PaymentRefunded;
import com.paylink.shared.Money;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Observer that captures payment and explicit notification events into the transactional outbox
 * inside the originating transaction. It never calls a provider or broker and swallows capture
 * errors so notification problems cannot roll back a payment (FR-22, NFR-3 / Hard Case 5).
 */
@Component
public class NotificationOutboxWriter {

    private static final Logger log = LoggerFactory.getLogger(NotificationOutboxWriter.class);

    private static final String EVENT_NOTIFICATION_REQUESTED = "NOTIFICATION_REQUESTED";

    private final NotificationOutboxRepository outboxRepository;
    private final NotificationMessageCodec codec;
    private final Clock clock;

    public NotificationOutboxWriter(
            NotificationOutboxRepository outboxRepository,
            NotificationMessageCodec codec,
            Clock clock) {
        this.outboxRepository = outboxRepository;
        this.codec = codec;
        this.clock = clock;
    }

    @EventListener
    public void on(PaymentCompleted event) {
        try {
            capturePaymentCompleted(event);
        } catch (RuntimeException ex) {
            log.error(
                    "Failed to capture PAYMENT_COMPLETED notification for payment {}; payment is"
                            + " unaffected",
                    event.reference(),
                    ex);
        }
    }

    @EventListener
    public void on(PaymentFailed event) {
        try {
            capturePaymentFailed(event);
        } catch (RuntimeException ex) {
            log.error(
                    "Failed to capture PAYMENT_FAILED notification for payment {}; payment is"
                            + " unaffected",
                    event.reference(),
                    ex);
        }
    }

    @EventListener
    public void on(PaymentRefunded event) {
        try {
            // AquaCo refusals publish PaymentFailed and PaymentRefunded in the same transaction.
            // The failed template already confirms that the hold was returned; do not send twice.
            if (outboxRepository.existsByReferenceAndEventType(
                    event.reference(), NotificationTemplateCodes.PAYMENT_FAILED)) {
                return;
            }
            capturePaymentRefunded(event);
        } catch (RuntimeException ex) {
            log.error(
                    "Failed to capture REFUND_COMPLETED notification for payment {}; payment is"
                            + " unaffected",
                    event.reference(),
                    ex);
        }
    }

    @EventListener
    public void on(NotificationRequested event) {
        try {
            captureRequested(event);
        } catch (RuntimeException ex) {
            log.error(
                    "Failed to capture requested notification {} for customer {}; caller is"
                            + " unaffected",
                    event.templateCode(),
                    event.customerId(),
                    ex);
        }
    }

    private void capturePaymentCompleted(PaymentCompleted event) {
        Instant occurredAt = event.occurredAt();
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("reference", event.reference());
        putIfPresent(variables, "billerCode", event.billerCode());
        putMoney(variables, "billAmount", event.billAmount());
        putMoney(variables, "fee", event.fee());
        putMoney(variables, "total", event.total());
        NotificationMessage message =
                new NotificationMessage(
                        deterministicEventId(
                                NotificationTemplateCodes.PAYMENT_COMPLETED, event.reference()),
                        NotificationTemplateCodes.PAYMENT_COMPLETED,
                        NotificationTemplateCodes.PAYMENT_COMPLETED,
                        null,
                        event.reference(),
                        event.customerId(),
                        null,
                        event.reference(),
                        event.billerCode(),
                        variables,
                        occurredAt.toString());
        store(message);
    }

    private void capturePaymentFailed(PaymentFailed event) {
        Instant occurredAt = event.occurredAt();
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("reference", event.reference());
        putIfPresent(variables, "billerCode", event.billerCode());
        putMoney(variables, "billAmount", event.billAmount());
        putMoney(variables, "fee", event.fee());
        putMoney(variables, "total", event.total());
        variables.put("reason", event.reason() == null ? "" : event.reason());
        NotificationMessage message =
                new NotificationMessage(
                        deterministicEventId(
                                NotificationTemplateCodes.PAYMENT_FAILED, event.reference()),
                        NotificationTemplateCodes.PAYMENT_FAILED,
                        NotificationTemplateCodes.PAYMENT_FAILED,
                        null,
                        event.reference(),
                        event.customerId(),
                        null,
                        event.reference(),
                        event.billerCode(),
                        variables,
                        occurredAt.toString());
        store(message);
    }

    private void capturePaymentRefunded(PaymentRefunded event) {
        Instant occurredAt = event.occurredAt();
        Map<String, String> variables = new LinkedHashMap<>();
        variables.put("reference", event.reference());
        putIfPresent(variables, "billerCode", event.billerCode());
        putMoney(variables, "billAmount", event.billAmount());
        putMoney(variables, "fee", event.fee());
        putMoney(variables, "total", event.total());
        NotificationMessage message =
                new NotificationMessage(
                        deterministicEventId(
                                NotificationTemplateCodes.REFUND_COMPLETED, event.reference()),
                        NotificationTemplateCodes.REFUND_COMPLETED,
                        NotificationTemplateCodes.REFUND_COMPLETED,
                        null,
                        event.reference(),
                        event.customerId(),
                        null,
                        event.reference(),
                        event.billerCode(),
                        variables,
                        occurredAt.toString());
        store(message);
    }

    private void captureRequested(NotificationRequested event) {
        Map<String, String> variables = new LinkedHashMap<>(event.variables());
        String reference = variables.getOrDefault("reference", "");
        String billerCode = variables.get("billerCode");
        String correlationId =
                event.correlationId() == null || event.correlationId().isBlank()
                        ? event.eventId().toString()
                        : event.correlationId();
        NotificationMessage message =
                new NotificationMessage(
                        event.eventId(),
                        EVENT_NOTIFICATION_REQUESTED,
                        event.templateCode(),
                        event.channel(),
                        correlationId,
                        event.customerId(),
                        event.recipient(),
                        reference.isBlank() ? null : reference,
                        billerCode,
                        variables,
                        event.occurredAt().toString());
        store(message);
    }

    private void store(NotificationMessage message) {
        if (outboxRepository.existsByEventId(message.eventId())) {
            return;
        }
        String payload = codec.encode(message);
        Instant now = clock.instant();
        NotificationOutboxEntry entry =
                NotificationOutboxEntry.pending(
                        UUID.randomUUID(),
                        message.eventId(),
                        message.eventType(),
                        truncate(message.reference(), 80),
                        truncate(message.correlationId(), 80),
                        payload,
                        now);
        outboxRepository.save(entry);
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private static UUID deterministicEventId(String eventType, String reference) {
        String key =
                eventType + ":" + Objects.requireNonNull(reference, "reference must not be null");
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    private static void putMoney(Map<String, String> variables, String key, Money money) {
        if (money != null) {
            variables.put(key, money.toJson());
        }
    }

    private static void putIfPresent(Map<String, String> variables, String key, String value) {
        if (value != null && !value.isBlank()) {
            variables.put(key, value);
        }
    }
}
