package com.paylink.notifications;

import com.paylink.notifications.application.NotificationsProperties;
import com.paylink.notifications.domain.MessageTemplate;
import com.paylink.notifications.domain.MessageTemplateRepository;
import com.paylink.notifications.domain.NotificationDelivery;
import com.paylink.notifications.domain.NotificationDeliveryRepository;
import com.paylink.notifications.domain.NotificationOutboxEntry;
import com.paylink.notifications.domain.NotificationOutboxRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** Shared in-memory fakes and seeded templates for notifications tests. */
public final class NotificationTestSupport {

    public static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");

    private NotificationTestSupport() {}

    public static NotificationsProperties properties(boolean brokerEnabled) {
        return new NotificationsProperties(
                3,
                Duration.ofSeconds(2),
                20,
                new NotificationsProperties.Broker(
                        brokerEnabled,
                        "paylink.notifications.exchange",
                        "paylink.notifications.queue",
                        "notification.requested"),
                50);
    }

    public static List<MessageTemplate> defaultTemplates() {
        return List.of(
                new MessageTemplate(
                        NotificationTemplateCodes.PAYMENT_COMPLETED,
                        NotificationChannel.SMS,
                        "PayLink: Payment {{reference}} to {{billerName}} completed. Bill"
                                + " {{billAmount}} EGP, fee {{fee}} EGP, total {{total}} EGP."),
                new MessageTemplate(
                        NotificationTemplateCodes.PAYMENT_COMPLETED,
                        NotificationChannel.PUSH,
                        "Payment {{reference}} to {{billerName}} completed. Bill {{billAmount}} EGP"
                                + " + fee {{fee}} EGP = {{total}} EGP."),
                new MessageTemplate(
                        NotificationTemplateCodes.PAYMENT_FAILED,
                        NotificationChannel.SMS,
                        "PayLink: Payment {{reference}} to {{billerName}} failed: {{reason}}. Held"
                                + " funds of {{total}} EGP were returned to your wallet."),
                new MessageTemplate(
                        NotificationTemplateCodes.PAYMENT_FAILED,
                        NotificationChannel.PUSH,
                        "Payment {{reference}} to {{billerName}} failed: {{reason}}. Your held"
                                + " funds ({{total}} EGP) were returned to your wallet."),
                new MessageTemplate(
                        NotificationTemplateCodes.REFUND_COMPLETED,
                        NotificationChannel.SMS,
                        "PayLink: Refund of {{total}} EGP for payment {{reference}} completed and"
                                + " credited to your wallet."),
                new MessageTemplate(
                        NotificationTemplateCodes.REFUND_COMPLETED,
                        NotificationChannel.PUSH,
                        "Refund completed: {{total}} EGP returned to your wallet for payment"
                                + " {{reference}}."),
                new MessageTemplate(
                        NotificationTemplateCodes.TOP_UP_COMPLETED,
                        NotificationChannel.SMS,
                        "PayLink: Top-up {{reference}} of {{amount}} EGP completed."),
                new MessageTemplate(
                        NotificationTemplateCodes.TOP_UP_COMPLETED,
                        NotificationChannel.PUSH,
                        "Top-up {{reference}} of {{amount}} EGP completed."));
    }

    public static final class MutableClock extends Clock {

        private Instant current;

        public MutableClock(Instant initial) {
            this.current = initial;
        }

        public void advance(Duration duration) {
            this.current = this.current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    public static final class InMemoryTemplateRepository implements MessageTemplateRepository {

        private final Map<String, MessageTemplate> templates = new LinkedHashMap<>();

        public InMemoryTemplateRepository() {
            this(defaultTemplates());
        }

        public InMemoryTemplateRepository(List<MessageTemplate> templates) {
            for (MessageTemplate template : templates) {
                save(template);
            }
        }

        public void save(MessageTemplate template) {
            templates.put(key(template.code(), template.channel()), template);
        }

        @Override
        public synchronized Optional<MessageTemplate> findActive(
                String code, NotificationChannel channel) {
            return Optional.ofNullable(templates.get(key(code, channel)));
        }

        private static String key(String code, NotificationChannel channel) {
            return code + ":" + channel;
        }
    }

    public static class InMemoryOutboxRepository implements NotificationOutboxRepository {

        private final Map<UUID, NotificationOutboxEntry> entries = new LinkedHashMap<>();

        @Override
        public synchronized boolean existsByEventId(UUID eventId) {
            return entries.values().stream().anyMatch(entry -> entry.eventId().equals(eventId));
        }

        @Override
        public synchronized boolean existsByReferenceAndEventType(
                String reference, String eventType) {
            return entries.values().stream()
                    .anyMatch(
                            entry ->
                                    reference.equals(entry.reference())
                                            && eventType.equals(entry.eventType()));
        }

        @Override
        public synchronized void save(NotificationOutboxEntry entry) {
            entries.put(entry.id(), entry);
        }

        @Override
        public synchronized List<NotificationOutboxEntry> findPending(int limit) {
            return entries.values().stream()
                    .filter(NotificationOutboxEntry::isPending)
                    .sorted(Comparator.comparing(NotificationOutboxEntry::createdAt))
                    .limit(limit)
                    .toList();
        }

        public synchronized List<NotificationOutboxEntry> all() {
            return List.copyOf(entries.values());
        }
    }

    public static final class InMemoryDeliveryRepository implements NotificationDeliveryRepository {

        private final Map<UUID, NotificationDelivery> deliveries = new LinkedHashMap<>();

        @Override
        public synchronized Optional<NotificationDelivery> findByEventIdAndChannel(
                UUID eventId, NotificationChannel channel) {
            return deliveries.values().stream()
                    .filter(
                            delivery ->
                                    delivery.eventId().equals(eventId)
                                            && delivery.channel() == channel)
                    .findFirst();
        }

        @Override
        public synchronized void save(NotificationDelivery delivery) {
            deliveries.put(delivery.id(), delivery);
        }

        @Override
        public synchronized Page<NotificationDelivery> findByCustomer(
                UUID customerId, NotificationChannel channel, int page, int size) {
            List<NotificationDelivery> matching =
                    deliveries.values().stream()
                            .filter(delivery -> delivery.customerId().equals(customerId))
                            .filter(delivery -> channel == null || delivery.channel() == channel)
                            .sorted(
                                    Comparator.comparing(NotificationDelivery::createdAt)
                                            .reversed())
                            .toList();
            int from = Math.min(page * size, matching.size());
            int to = Math.min(from + size, matching.size());
            return new PageImpl<>(
                    matching.subList(from, to), PageRequest.of(page, size), matching.size());
        }

        public synchronized void clear() {
            deliveries.clear();
        }

        public synchronized List<NotificationDelivery> all() {
            return new ArrayList<>(deliveries.values());
        }

        public synchronized NotificationDelivery forChannel(
                UUID eventId, NotificationChannel channel) {
            return findByEventIdAndChannel(eventId, channel).orElseThrow();
        }
    }
}
